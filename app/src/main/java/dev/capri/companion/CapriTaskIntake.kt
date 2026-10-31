package dev.capri.companion

/**
 * Public application boundary for creating durable autonomous work.
 * Only explicitly registered, local-safe handlers can be submitted here.
 */
class CapriTaskIntake(
    private val repository: CapriTaskRepository,
    private val scheduler: CapriTaskScheduler,
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    fun submitLocalObjective(
        title: String,
        objective: String,
        priority: Int = 1,
        handlerId: String = "capri.objective_plan"
    ): CapriEngineeringTask {
        require(title.isNotBlank()) { "A task title is required" }
        require(objective.isNotBlank()) { "A task objective is required" }
        require(priority in 0..10) { "Priority must be between 0 and 10" }
        require(handlerId in LOCAL_HANDLER_ALLOWLIST) { "Handler is not approved for local task intake" }

        val timestamp = now()
        val task = CapriEngineeringTask(
            title = title.trim().take(120),
            objective = objective.trim().take(4_000),
            handlerId = handlerId,
            priority = priority,
            risk = CapriTaskRisk.SAFE_LOCAL,
            createdAtMillis = timestamp
        )
        scheduler.enqueue(task)
        return requireNotNull(repository.get(task.id))
    }

    fun queuedTasks(): List<CapriEngineeringTask> =
        repository.all().filter { it.state == CapriTaskState.QUEUED }
            .sortedWith(compareByDescending<CapriEngineeringTask> { it.priority }
                .thenBy { it.createdAtMillis })

    companion object {
        private val LOCAL_HANDLER_ALLOWLIST = setOf("capri.self_check", "capri.objective_plan", "capri.failure_review")
    }
}
