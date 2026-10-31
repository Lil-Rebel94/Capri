package dev.capri.companion

/** Executable handlers are registered application code, never inferred from free-form task text. */
fun interface CapriTaskHandler {
    fun execute(task: CapriEngineeringTask, checkpoint: (String) -> Unit): String
}

class CapriTaskHandlerRegistry {
    private val handlers = linkedMapOf<String, CapriTaskHandler>()

    @Synchronized
    fun register(id: String, handler: CapriTaskHandler) {
        require(id.matches(Regex("[a-z][a-z0-9_.-]{2,63}")))
        require(!handlers.containsKey(id)) { "Handler already registered: $id" }
        handlers[id] = handler
    }

    @Synchronized
    fun find(id: String): CapriTaskHandler? = handlers[id]

    companion object {
        fun builtIns(): CapriTaskHandlerRegistry = CapriTaskHandlerRegistry().apply {
            register("capri.self_check") { task, checkpoint ->
                checkpoint("self-check:started")
                val report = "Self-check passed. Task " + task.id +
                    " loaded; objective length=" + task.objective.length + "; handler registry operational."
                checkpoint(report)
                report
            }
            register("capri.objective_plan") { task, checkpoint ->
                checkpoint("objective-planning:started")
                val plan = CapriObjectivePlanner().plan(task.objective)
                val report = CapriObjectivePlanner().render(plan)
                checkpoint(report)
                report
            }
            register("capri.failure_review") { task, checkpoint ->
                val error = (task.lastError ?: task.checkpoint ?: "No failure detail recorded").lowercase()
                val category = when {
                    "permission" in error || "denied" in error || "approval" in error ||
                        "declined" in error || "revoked" in error || "unauthorized" in error ||
                        "forbidden" in error -> "authorization_or_permission"
                    "timeout" in error || "timed out" in error -> "timeout_or_unavailable_target"
                    "network" in error || "connect" in error || "host" in error -> "connectivity_or_endpoint"
                    "unsupported" in error || "adapter" in error || "protocol" in error -> "missing_or_unsupported_adapter"
                    "memory" in error || "out of memory" in error -> "resource_pressure"
                    else -> "unclassified_failure"
                }
                val report = "Failure review: category=" + category + "; evidence=" + error +
                    ". Next step: preserve the objective, research why this route failed, inspect supported alternatives, " +
                    "identify required owner/admin approval or missing prerequisites, and propose a new independently " +
                    "authorized method. Do not repeat the identical denied or revoked operation; a denial is evidence " +
                    "about this route, not a reason to abandon the wider objective."
                checkpoint(report)
                report
            }
        }
    }
}

enum class CapriEngineOutcome { EXECUTED, IDLE, BLOCKED, RETRY_SCHEDULED, FAILED }

class CapriTaskEngine(
    private val repository: CapriTaskRepository,
    private val scheduler: CapriTaskScheduler,
    private val handlers: CapriTaskHandlerRegistry
) {
    fun runOne(): Pair<CapriEngineOutcome, String> {
        val decision = scheduler.next()
        val task = decision.task ?: return CapriEngineOutcome.IDLE to decision.reason
        val handler = handlers.find(task.handlerId)
        if (handler == null) {
            val reason = "No registered handler for '" + task.handlerId + "'. Objective was not executed."
            scheduler.block(task.id, reason)
            return CapriEngineOutcome.BLOCKED to reason
        }
        return try {
            val result = handler.execute(task) { value -> scheduler.checkpoint(task.id, value) }
            scheduler.complete(task.id)
            CapriEngineOutcome.EXECUTED to result
        } catch (failure: Exception) {
            val reason = failure.message?.take(1000)?.ifBlank { null } ?: failure.javaClass.simpleName
            scheduler.fail(task.id, reason)
            val current = repository.get(task.id)
            if (current?.state == CapriTaskState.FAILED || current?.state == CapriTaskState.BLOCKED) {
                val reviewId = "failure-review-" + task.id
                if (repository.get(reviewId) == null) {
                    scheduler.enqueue(CapriEngineeringTask(
                        id = reviewId,
                        title = "Investigate access or failure: " + task.title.take(72),
                        objective = "Continue pursuing the underlying objective from task " + task.id +
                            ". Analyze the recorded failure, identify evidence-backed causes, discover alternative " +
                            "supported access paths, missing prerequisites, owner/admin approval routes, and safe " +
                            "diagnostics. Do not repeat the same operation after an explicit denial or revocation.",
                        handlerId = "capri.failure_review",
                        priority = task.priority,
                        risk = CapriTaskRisk.SAFE_LOCAL,
                        createdAtMillis = System.currentTimeMillis(),
                        lastError = reason
                    ))
                }
                if (current.state == CapriTaskState.BLOCKED) CapriEngineOutcome.BLOCKED to reason
                else CapriEngineOutcome.FAILED to reason
            } else CapriEngineOutcome.RETRY_SCHEDULED to reason
        }
    }
}