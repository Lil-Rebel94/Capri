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