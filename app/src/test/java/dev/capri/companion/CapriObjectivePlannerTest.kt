package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test

class CapriObjectivePlannerTest {
    private val planner = CapriObjectivePlanner()

    @Test fun softwareObjectivesReceiveVerificationOrientedSteps() {
        val plan = planner.plan("Implement a durable memory module")
        assertEquals("software_engineering", plan.category)
        assertTrue(plan.steps.any { it.contains("Implement") })
        assertTrue(plan.steps.any { it.contains("checks") })
        assertTrue(plan.completionEvidence.isNotEmpty())
    }

    @Test fun researchObjectivesRequireTraceableEvidence() {
        val plan = planner.plan("Research local-first AI memory systems")
        assertEquals("research", plan.category)
        assertTrue(plan.steps.any { it.contains("source references") })
        assertTrue(plan.steps.any { it.contains("unresolved") })
    }

    @Test fun deviceObjectivesIncludeExactAuthorizationChecks() {
        val plan = planner.plan("Investigate USB device capability")
        assertEquals("device_capability", plan.category)
        assertTrue(plan.steps.any { it.contains("authorization") })
    }

    @Test fun renderedPlanDoesNotClaimExecution() {
        val rendered = planner.render(planner.plan("Build a capability"))
        assertTrue(rendered.contains("execution has not yet been performed"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun blankObjectiveIsRejected() {
        planner.plan("  ")
    }
}
