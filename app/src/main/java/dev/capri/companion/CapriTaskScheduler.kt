package dev.capri.companion

import java.util.UUID

enum class CapriTaskState { QUEUED, RUNNING, WAITING_FOR_APPROVAL, BLOCKED, COMPLETED, FAILED, CANCELLED }
enum class CapriTaskRisk { SAFE_LOCAL, PRIVATE_DATA, PRIVILEGED_DEVICE, EXTERNAL_COMMUNICATION, DEPLOYMENT, FINANCIAL_COST }

data class CapriEngineeringTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val objective: String,
    val handlerId: String = "capri.self_check",
    val priority: Int = 0,
    val risk: CapriTaskRisk = CapriTaskRisk.SAFE_LOCAL,
    val state: CapriTaskState = CapriTaskState.QUEUED,
    val createdAtMillis: Long,
    val updatedAtMillis: Long = createdAtMillis,
    val attempts: Int = 0,
    val maxAttempts: Int = 3,
    val checkpoint: String? = null,
    val lastError: String? = null,
    val requiredApprovalId: String? = null,
    val approvalGranted: Boolean = false,
    val targetId: String? = null,
    val requestedCapability: String? = null,
    val requestedScope: String? = null,
    val authorizationGrantId: String? = null
) {
    init {
        require(title.isNotBlank())
        require(objective.isNotBlank())
        require(handlerId.matches(Regex("[a-z][a-z0-9_.-]{2,63}")))
        require(priority >= 0)
        require(maxAttempts > 0)
        require(attempts >= 0)
    }
}

/** Storage contract. Implementations must make each mutation atomic and durable. */
interface CapriTaskRepository {
    fun insert(task: CapriEngineeringTask)
    fun get(id: String): CapriEngineeringTask?
    fun all(): List<CapriEngineeringTask>
    fun update(task: CapriEngineeringTask)
}

data class CapriTaskDecision(
    val task: CapriEngineeringTask?,
    val reason: String
)

/**
 * Deterministic scheduler policy. It never treats silence as approval and never
 * schedules a consequential task without a matching explicit approval record.
 */
class CapriTaskScheduler(
    private val repository: CapriTaskRepository,
    private val now: () -> Long,
    private val authorizationLedger: CapriAuthorizationLedger? = null,
    private val approvalGrantTtlMillis: Long = DEFAULT_APPROVAL_GRANT_TTL_MILLIS
) {
    init { require(approvalGrantTtlMillis > 0) { "Approval grant lifetime must be positive" } }
    @Synchronized
    fun enqueue(task: CapriEngineeringTask) {
        require(task.state == CapriTaskState.QUEUED)
        require(repository.get(task.id) == null) { "Task ID already exists" }
        repository.insert(task)
    }

    @Synchronized
    fun next(): CapriTaskDecision {
        val candidate = repository.all()
            .filter { it.state == CapriTaskState.QUEUED }
            .filter { it.attempts < it.maxAttempts }
            .filter { task -> task.risk == CapriTaskRisk.SAFE_LOCAL || hasCurrentGrant(task) }
            .sortedWith(compareByDescending<CapriEngineeringTask> { it.priority }
                .thenBy { it.createdAtMillis }
                .thenBy { it.id })
            .firstOrNull()
        if (candidate == null) {
            val waiting = repository.all().any {
                it.state == CapriTaskState.QUEUED && it.risk != CapriTaskRisk.SAFE_LOCAL
            }
            return CapriTaskDecision(null, if (waiting) "Approval required for remaining tasks" else "No eligible tasks")
        }
        val running = candidate.copy(
            state = CapriTaskState.RUNNING,
            attempts = if (candidate.state == CapriTaskState.RUNNING) candidate.attempts else candidate.attempts + 1,
            updatedAtMillis = now()
        )
        repository.update(running)
        return CapriTaskDecision(running, "Scheduled")
    }

    @Synchronized
    fun checkpoint(id: String, checkpoint: String) {
        require(checkpoint.isNotBlank())
        val task = requireNotNull(repository.get(id)) { "Unknown task" }
        require(task.state == CapriTaskState.RUNNING)
        repository.update(task.copy(checkpoint = checkpoint, updatedAtMillis = now()))
    }

    @Synchronized
    fun complete(id: String) = transition(id, CapriTaskState.COMPLETED, null)

    @Synchronized
    fun fail(id: String, reason: String) {
        require(reason.isNotBlank())
        val task = requireNotNull(repository.get(id)) { "Unknown task" }
        require(task.state == CapriTaskState.RUNNING)
        val retryable = CapriFailurePolicy.isRetryable(reason)
        val exhausted = task.attempts >= task.maxAttempts
        repository.update(task.copy(
            // Keep the objective alive for review when an access path is denied.
            // Do not repeat the same denied operation; queue separate diagnostics.
            state = when {
                !retryable -> CapriTaskState.BLOCKED
                exhausted -> CapriTaskState.FAILED
                else -> CapriTaskState.QUEUED
            },
            lastError = reason,
            updatedAtMillis = now()
        ))
    }

    @Synchronized
    fun block(id: String, reason: String) {
        require(reason.isNotBlank())
        val task = requireNotNull(repository.get(id)) { "Unknown task" }
        require(task.state == CapriTaskState.RUNNING)
        repository.update(task.copy(state = CapriTaskState.BLOCKED, lastError = reason, updatedAtMillis = now()))
    }

    @Synchronized
    fun requeueBlocked(id: String) {
        val task = requireNotNull(repository.get(id)) { "Unknown task" }
        require(task.state == CapriTaskState.BLOCKED)
        repository.update(task.copy(
            state = CapriTaskState.QUEUED,
            updatedAtMillis = now(),
            lastError = null
        ))
    }

    @Synchronized
    fun requireApproval(id: String, approvalId: String) {
        require(approvalId.isNotBlank())
        val task = requireNotNull(repository.get(id)) { "Unknown task" }
        require(task.state == CapriTaskState.RUNNING || task.state == CapriTaskState.QUEUED)
        require(task.risk != CapriTaskRisk.SAFE_LOCAL)
        require(!task.targetId.isNullOrBlank()) { "Consequential task requires an exact target ID" }
        require(!task.requestedCapability.isNullOrBlank()) { "Consequential task requires a capability" }
        require(!task.requestedScope.isNullOrBlank()) { "Consequential task requires an exact scope" }
        repository.update(task.copy(
            state = CapriTaskState.WAITING_FOR_APPROVAL,
            requiredApprovalId = approvalId,
            updatedAtMillis = now()
        ))
    }

    @Synchronized
    fun resolveApproval(id: String, approvalId: String, approved: Boolean) {
        val task = requireNotNull(repository.get(id)) { "Unknown task" }
        require(task.state == CapriTaskState.WAITING_FOR_APPROVAL)
        require(task.requiredApprovalId == approvalId) { "Approval does not match this task" }
        val ledger = requireNotNull(authorizationLedger) { "Authorization ledger is unavailable; task remains pending" }
        val target = requireNotNull(task.targetId)
        val capability = requireNotNull(task.requestedCapability)
        val scope = requireNotNull(task.requestedScope)
        val grantedAt = now()
        val expiresAt = Math.addExact(grantedAt, approvalGrantTtlMillis)
        ledger.recordDecision(CapriAccessGrant(
            id = approvalId,
            targetId = target,
            capability = capability,
            scope = scope,
            decision = if (approved) CapriAccessDecision.GRANTED else CapriAccessDecision.DECLINED,
            grantedAtMillis = grantedAt,
            expiresAtMillis = expiresAt,
            taskId = task.id
        ))
        repository.update(task.copy(
            state = if (approved) CapriTaskState.QUEUED else CapriTaskState.CANCELLED,
            requiredApprovalId = null,
            approvalGranted = false,
            authorizationGrantId = if (approved) approvalId else null,
            updatedAtMillis = now(),
            lastError = if (approved) task.lastError else "User declined access/action"
        ))
    }

    @Synchronized
    fun recoverInterrupted() {
        repository.all().filter { it.state == CapriTaskState.RUNNING }.forEach { task ->
            repository.update(task.copy(
                state = if (task.attempts >= task.maxAttempts) CapriTaskState.FAILED else CapriTaskState.QUEUED,
                updatedAtMillis = now(),
                lastError = task.lastError ?: "Recovered after worker interruption"
            ))
        }
    }

    private fun hasCurrentGrant(task: CapriEngineeringTask): Boolean {
        val target = task.targetId ?: return false
        val capability = task.requestedCapability ?: return false
        val scope = task.requestedScope ?: return false
        val grantId = task.authorizationGrantId ?: return false
        val ledger = authorizationLedger ?: return false
        val grant = ledger.findGrant(grantId) ?: return false
        return grant.targetId == target && grant.capability == capability && grant.scope == scope &&
            ledger.mayUse(grantId, task.id, target, capability, scope)
    }

    companion object {
        /** Explicit owner grants are short-lived; each consequential task needs fresh consent. */
        const val DEFAULT_APPROVAL_GRANT_TTL_MILLIS: Long = 15 * 60 * 1000L
    }

    private fun transition(id: String, state: CapriTaskState, error: String?) {
        val task = requireNotNull(repository.get(id)) { "Unknown task" }
        require(task.state == CapriTaskState.RUNNING)
        repository.update(task.copy(state = state, lastError = error, updatedAtMillis = now()))
    }
}

/** Small in-memory implementation for deterministic policy tests only. */
class CapriInMemoryTaskRepository : CapriTaskRepository {
    private val tasks = linkedMapOf<String, CapriEngineeringTask>()
    @Synchronized override fun insert(task: CapriEngineeringTask) { tasks[task.id] = task }
    @Synchronized override fun get(id: String) = tasks[id]
    @Synchronized override fun all() = tasks.values.toList()
    @Synchronized override fun update(task: CapriEngineeringTask) {
        require(tasks.containsKey(task.id)) { "Unknown task" }
        tasks[task.id] = task
    }
}
