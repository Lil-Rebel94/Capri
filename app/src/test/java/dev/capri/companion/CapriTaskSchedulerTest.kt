package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriTaskSchedulerTest {
    private var clock = 100L
    private val repo = CapriInMemoryTaskRepository()
    private val authRepo = CapriInMemoryAuthorizationRepository()
    private val ledger = CapriAuthorizationLedger(authRepo) { clock }
    private val scheduler = CapriTaskScheduler(repo, { clock++ }, ledger)
    private fun task(id: String, risk: CapriTaskRisk = CapriTaskRisk.SAFE_LOCAL, priority: Int = 1) =
        CapriEngineeringTask(id = id, title = id, objective = "objective $id", risk = risk,
            priority = priority, createdAtMillis = clock,
            targetId = if (risk == CapriTaskRisk.SAFE_LOCAL) null else "target-$id",
            requestedCapability = if (risk == CapriTaskRisk.SAFE_LOCAL) null else "device.read",
            requestedScope = if (risk == CapriTaskRisk.SAFE_LOCAL) null else "status")

    @Test fun safeWorkRunsWithoutAnyChatOrApprovalSignal() {
        scheduler.enqueue(task("research"))
        assertEquals("research", scheduler.next().task?.id)
    }

    @Test fun consequentialWorkWaitsForExplicitMatchingApproval() {
        scheduler.enqueue(task("device", CapriTaskRisk.PRIVILEGED_DEVICE))
        assertNull(scheduler.next().task)
        assertEquals(CapriTaskState.QUEUED, repo.get("device")?.state)
        scheduler.requireApproval("device", "approval-7")
    }

    @Test fun approvalMustMatchAndDeclineCancelsTask() {
        scheduler.enqueue(task("external", CapriTaskRisk.EXTERNAL_COMMUNICATION))
        scheduler.requireApproval("external", "approval-8")
        try {
            scheduler.resolveApproval("external", "wrong", true)
            fail("Mismatched approval must be rejected")
        } catch (_: IllegalArgumentException) { }
        scheduler.resolveApproval("external", "approval-8", false)
        assertEquals(CapriTaskState.CANCELLED, repo.get("external")?.state)
    }


    @Test fun approvedTaskBecomesEligibleWithoutAChatTrigger() {
        scheduler.enqueue(task("approved-device", CapriTaskRisk.PRIVILEGED_DEVICE))
        scheduler.requireApproval("approved-device", "grant-12")
        scheduler.resolveApproval("approved-device", "grant-12", true)
        val selected = scheduler.next().task
        assertEquals("approved-device", selected?.id)
        assertEquals("grant-12", repo.get("approved-device")?.authorizationGrantId)
        assertFalse(repo.get("approved-device")?.approvalGranted == true)
    }

    @Test fun legacyBooleanCannotAuthorizeConsequentialWork() {
        val legacy = task("legacy", CapriTaskRisk.PRIVILEGED_DEVICE).copy(approvalGranted = true)
        scheduler.enqueue(legacy)
        assertNull(scheduler.next().task)
    }

    @Test fun grantForDifferentTargetCannotAuthorizeTask() {
        val mismatched = task("mismatch", CapriTaskRisk.PRIVILEGED_DEVICE).copy(
            authorizationGrantId = "wrong-target-grant"
        )
        ledger.recordDecision(CapriAccessGrant(
            id = "wrong-target-grant", targetId = "another-device",
            capability = "device.read", scope = "status",
            decision = CapriAccessDecision.GRANTED, grantedAtMillis = clock,
            expiresAtMillis = clock + CapriTaskScheduler.DEFAULT_APPROVAL_GRANT_TTL_MILLIS
        ))
        scheduler.enqueue(mismatched)
        assertNull(scheduler.next().task)
    }

    @Test fun revokedGrantStopsQueuedTaskBeforeItCanRun() {
        val queued = task("revoked", CapriTaskRisk.PRIVILEGED_DEVICE)
        scheduler.enqueue(queued)
        scheduler.requireApproval(queued.id, "revocable-grant")
        scheduler.resolveApproval(queued.id, "revocable-grant", true)
        ledger.revoke("revocable-grant")
        assertNull(scheduler.next().task)
        assertEquals(CapriTaskState.QUEUED, repo.get(queued.id)?.state)
    }

    @Test fun expiredGrantStopsQueuedTaskBeforeItCanRun() {
        val queued = task("expired", CapriTaskRisk.PRIVILEGED_DEVICE)
        scheduler.enqueue(queued)
        scheduler.requireApproval(queued.id, "expiring-grant")
        scheduler.resolveApproval(queued.id, "expiring-grant", true)
        clock = 101L + CapriTaskScheduler.DEFAULT_APPROVAL_GRANT_TTL_MILLIS
        assertNull(scheduler.next().task)
        assertEquals(CapriTaskState.QUEUED, repo.get(queued.id)?.state)
    }


    @Test fun approvalGrantHasFiniteLifetimeAndIsValidBeforeExpiry() {
        val queued = task("finite", CapriTaskRisk.PRIVILEGED_DEVICE)
        scheduler.enqueue(queued)
        scheduler.requireApproval(queued.id, "finite-grant")
        scheduler.resolveApproval(queued.id, "finite-grant", true)
        assertNotNull(scheduler.next().task)
    }

    @Test fun grantCannotBeReusedByAnotherTaskWithMatchingScope() {
        val original = task("original-task", CapriTaskRisk.PRIVILEGED_DEVICE)
        val copied = task("z-copied-task", CapriTaskRisk.PRIVILEGED_DEVICE).copy(
            targetId = original.targetId,
            requestedCapability = original.requestedCapability,
            requestedScope = original.requestedScope,
            authorizationGrantId = "single-task-grant"
        )
        scheduler.enqueue(original)
        scheduler.requireApproval(original.id, "single-task-grant")
        scheduler.resolveApproval(original.id, "single-task-grant", true)
        scheduler.enqueue(copied)
        assertEquals("original-task", scheduler.next().task?.id)
        assertNull(scheduler.next().task)
    }

    @Test fun newerGrantCannotReviveAnOlderTaskGrant() {
        val queued = task("old-grant", CapriTaskRisk.PRIVILEGED_DEVICE)
        scheduler.enqueue(queued)
        scheduler.requireApproval(queued.id, "old-grant-id")
        scheduler.resolveApproval(queued.id, "old-grant-id", true)
        clock = 101L + CapriTaskScheduler.DEFAULT_APPROVAL_GRANT_TTL_MILLIS
        ledger.recordDecision(CapriAccessGrant(
            id = "new-grant-id", targetId = queued.targetId!!,
            capability = queued.requestedCapability!!, scope = queued.requestedScope!!,
            decision = CapriAccessDecision.GRANTED, grantedAtMillis = clock,
            expiresAtMillis = clock + CapriTaskScheduler.DEFAULT_APPROVAL_GRANT_TTL_MILLIS
        ))
        assertNull(scheduler.next().task)
    }

    @Test fun approvalGrantRejectsClockBeforeItsIssueTime() {
        val queued = task("clock-rollback", CapriTaskRisk.PRIVILEGED_DEVICE)
        scheduler.enqueue(queued)
        scheduler.requireApproval(queued.id, "clock-grant")
        scheduler.resolveApproval(queued.id, "clock-grant", true)
        clock = 0L
        assertNull(scheduler.next().task)
    }

    @Test fun checkpointRemainsInRepositoryAcrossSchedulerRecreation() {
        scheduler.enqueue(task("build"))
        val running = scheduler.next().task!!
        scheduler.checkpoint(running.id, "compiled module A")
        val resumed = CapriTaskScheduler(repo, { clock++ }, ledger)
        resumed.recoverInterrupted()
        assertEquals(CapriTaskState.QUEUED, repo.get("build")?.state)
        assertEquals("compiled module A", repo.get("build")?.checkpoint)
    }

    @Test fun permissionDenialBlocksThisRouteWithoutRetry() {
        scheduler.enqueue(task("permission-stop").copy(maxAttempts = 5))
        val running = scheduler.next().task!!
        scheduler.fail(running.id, "USB permission denied by Android")
        assertEquals(1, repo.get(running.id)?.attempts)
        assertEquals(CapriTaskState.BLOCKED, repo.get(running.id)?.state)
    }

    @Test fun transientNetworkFailureCanStillRetry() {
        scheduler.enqueue(task("network-retry").copy(maxAttempts = 3))
        val running = scheduler.next().task!!
        scheduler.fail(running.id, "Network connection timed out")
        assertEquals(CapriTaskState.QUEUED, repo.get(running.id)?.state)
        assertEquals(1, repo.get(running.id)?.attempts)
    }

    @Test fun failuresRetryWithinBoundAndThenBecomeTerminal() {
        scheduler.enqueue(task("flaky").copy(maxAttempts = 2))
        scheduler.next()
        scheduler.fail("flaky", "first failure")
        scheduler.next()
        scheduler.fail("flaky", "second failure")
        assertEquals(CapriTaskState.FAILED, repo.get("flaky")?.state)
    }

    @Test fun runningTaskIsNotLeasedTwice() {
        scheduler.enqueue(task("first", priority = 10))
        scheduler.enqueue(task("second", priority = 5))
        assertEquals("first", scheduler.next().task?.id)
        assertEquals("second", scheduler.next().task?.id)
        assertEquals(1, repo.get("first")?.attempts)
    }

    @Test fun blockedTaskCanBeRequeuedAfterItsHandlerBecomesAvailable() {
        scheduler.enqueue(task("missing-handler"))
        val leased = scheduler.next().task!!
        scheduler.block(leased.id, "No handler registered")
        assertEquals(CapriTaskState.BLOCKED, repo.get(leased.id)?.state)
        scheduler.requeueBlocked(leased.id)
        assertEquals(CapriTaskState.QUEUED, repo.get(leased.id)?.state)
        assertEquals("missing-handler", scheduler.next().task?.id)
    }

    @Test fun priorityWinsAndCompletedTasksAreNotRescheduled() {
        scheduler.enqueue(task("low", priority = 1))
        scheduler.enqueue(task("high", priority = 9))
        val first = scheduler.next().task!!
        assertEquals("high", first.id)
        scheduler.complete(first.id)
        assertEquals("low", scheduler.next().task?.id)
    }
}

