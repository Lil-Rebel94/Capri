package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriTaskEngineTest {
    private var clock = 100L
    private fun scheduler(repo: CapriTaskRepository) = CapriTaskScheduler(repo) { ++clock }
    private fun task(handlerId: String, id: String = "task-$handlerId") = CapriEngineeringTask(
        id = id,
        title = "Engine test",
        objective = "Exercise the registered handler path",
        handlerId = handlerId,
        risk = CapriTaskRisk.SAFE_LOCAL,
        createdAtMillis = clock
    )

    @Test fun objectivePlanHandlerStoresAnInspectableCheckpoint() {
        val repo = CapriInMemoryTaskRepository()
        val scheduler = CapriTaskScheduler(repo, { 100L })
        val registry = CapriTaskHandlerRegistry.builtIns()
        val task = CapriEngineeringTask(
            id = "plan-software", title = "Plan software work",
            objective = "Implement a durable memory module",
            handlerId = "capri.objective_plan",
            risk = CapriTaskRisk.SAFE_LOCAL, createdAtMillis = 100L
        )
        scheduler.enqueue(task)
        val engine = CapriTaskEngine(repo, scheduler, registry)
        val result = engine.runOne()
        assertEquals(CapriEngineOutcome.EXECUTED, result.first)
        assertTrue(result.second.contains("software_engineering"))
        assertTrue(result.second.contains("execution has not yet been performed"))
        assertEquals(CapriTaskState.COMPLETED, repo.get(task.id)?.state)
        assertEquals(result.second, repo.get(task.id)?.checkpoint)
    }

    @Test fun registeredHandlerExecutesAndCompletesTask() {
        val repo = CapriInMemoryTaskRepository()
        val scheduler = scheduler(repo)
        scheduler.enqueue(task("capri.self_check"))
        val engine = CapriTaskEngine(repo, scheduler, CapriTaskHandlerRegistry.builtIns())
        val result = engine.runOne()
        assertEquals(CapriEngineOutcome.EXECUTED, result.first)
        assertEquals(CapriTaskState.COMPLETED, repo.get("task-capri.self_check")?.state)
        assertTrue(repo.get("task-capri.self_check")?.checkpoint?.contains("Self-check passed") == true)
    }

    @Test fun unknownHandlerIsBlockedWithoutExecutingObjective() {
        val repo = CapriInMemoryTaskRepository()
        val scheduler = scheduler(repo)
        scheduler.enqueue(task("capri.unregistered"))
        val result = CapriTaskEngine(repo, scheduler, CapriTaskHandlerRegistry.builtIns()).runOne()
        assertEquals(CapriEngineOutcome.BLOCKED, result.first)
        assertEquals(CapriTaskState.BLOCKED, repo.get("task-capri.unregistered")?.state)
    }

    @Test fun permissionDenialPreservesObjectiveAndCreatesAlternativePathReview() {
        val repo = CapriInMemoryTaskRepository()
        val scheduler = scheduler(repo)
        scheduler.enqueue(task("capri.exploding", "terminal-task").copy(maxAttempts = 1))
        val registry = CapriTaskHandlerRegistry().apply {
            register("capri.exploding") { _, _ -> error("USB permission denied") }
            register("capri.failure_review") { task, checkpoint ->
                val error = task.lastError ?: "missing evidence"
                val report = "reviewed: " + error
                checkpoint(report)
                report
            }
        }
        val engine = CapriTaskEngine(repo, scheduler, registry)
        assertEquals(CapriEngineOutcome.BLOCKED, engine.runOne().first)
        val review = repo.get("failure-review-terminal-task")
        assertEquals(CapriTaskState.QUEUED, review?.state)
        assertTrue(review?.objective?.contains("alternative supported access paths") == true)
        assertEquals("USB permission denied", review?.lastError)
        assertEquals(CapriEngineOutcome.EXECUTED, engine.runOne().first)
        assertEquals(CapriTaskState.COMPLETED, repo.get("failure-review-terminal-task")?.state)
    }

    @Test fun engineReportsIdleWhenNoTaskIsEligible() {
        val repo = CapriInMemoryTaskRepository()
        val result = CapriTaskEngine(repo, scheduler(repo), CapriTaskHandlerRegistry.builtIns()).runOne()
        assertEquals(CapriEngineOutcome.IDLE, result.first)
    }

    @Test fun handlerFailureIsRetriedByScheduler() {
        val repo = CapriInMemoryTaskRepository()
        val scheduler = scheduler(repo)
        scheduler.enqueue(task("capri.exploding"))
        val registry = CapriTaskHandlerRegistry().apply {
            register("capri.exploding") { _, _ -> error("simulated handler failure") }
        }
        val result = CapriTaskEngine(repo, scheduler, registry).runOne()
        assertEquals(CapriEngineOutcome.RETRY_SCHEDULED, result.first)
        assertEquals(CapriTaskState.QUEUED, repo.get("task-capri.exploding")?.state)
        assertEquals("simulated handler failure", repo.get("task-capri.exploding")?.lastError)
    }
}