package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriDevelopmentIntakeTest {
    @Test fun requestsAcrossTopicsAreAcceptedWithoutTopicFiltering() {
        listOf(
            "Research how my TV exposes its documented control interface.",
            "Learn how operating-system privilege models work.",
            "Build a local diagnostic tool.",
            "Explore a difficult technical subject."
        ).forEachIndexed { index, value ->
            assertNotNull(CapriDevelopmentIntake.receive("req_$index", value))
        }
    }

    @Test fun addAndExecuteRequestsAreOwnerGated() {
        val add = CapriDevelopmentIntake.receive("add_1", "Install and add a tool for my TV.")
        assertEquals(CapriDevelopmentIntent.ADD_CAPABILITY, add?.intent)
        val execute = CapriDevelopmentIntake.receive("exec_1", "Use the tool to control my TV.")!!
        assertEquals(CapriDevelopmentIntent.EXECUTE_OWNER_DIRECTED, execute.intent)
        assertNull(CapriDevelopmentIntake.advance(execute, CapriDevelopmentStage.ACTIVE))
        val approved = CapriDevelopmentIntake.advance(
            execute, CapriDevelopmentStage.OWNER_APPROVED, explicitOwnerApproval = true
        )!!
        assertNotNull(CapriDevelopmentIntake.advance(approved, CapriDevelopmentStage.ACTIVE))
    }

    @Test fun invalidOrEmptyRequestsAreNotStored() {
        assertNull(CapriDevelopmentIntake.receive("bad id", "Build something"))
        assertNull(CapriDevelopmentIntake.receive("valid_id", "  "))
    }

    @Test fun planningRepliesDoNotMarkBuildOrExecutionAsComplete() {
        assertEquals(
            CapriDevelopmentStage.COMPLETE,
            CapriDevelopmentIntake.outcomeStage(CapriDevelopmentIntent.RESEARCH)
        )
        assertEquals(
            CapriDevelopmentStage.COMPLETE,
            CapriDevelopmentIntake.outcomeStage(CapriDevelopmentIntent.DESIGN)
        )
        listOf(
            CapriDevelopmentIntent.BUILD,
            CapriDevelopmentIntent.ADD_CAPABILITY,
            CapriDevelopmentIntent.EXECUTE_OWNER_DIRECTED
        ).forEach { intent ->
            assertEquals(CapriDevelopmentStage.PAUSED, CapriDevelopmentIntake.outcomeStage(intent))
        }
    }

    @Test fun completedRequestsCannotBeReopened() {
        val request = CapriDevelopmentIntake.receive("done_1", "Research this topic")!!
            .copy(stage = CapriDevelopmentStage.COMPLETE)
        assertNull(CapriDevelopmentIntake.advance(request, CapriDevelopmentStage.RESEARCHING))
    }
}
