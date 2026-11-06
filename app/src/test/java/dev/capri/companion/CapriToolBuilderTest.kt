package dev.capri.companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapriToolBuilderTest {
    private fun request(
        risk: ToolRisk = ToolRisk.READ_ONLY,
        capabilities: Set<String> = setOf("files.read")
    ) = ToolBuildRequest(
        id = "read_project_docs",
        goal = "Read project documentation and summarize it.",
        reasonMissing = "No document summary tool is registered.",
        requestedCapabilities = capabilities,
        risk = risk
    )

    @Test fun proposalNeverClaimsToExecuteGeneratedCode() {
        val proposal = CapriToolBuilder.propose(request())
        assertEquals(ToolBuildStage.PROPOSED, proposal.stage)
        assertTrue(proposal.implementationReference == null)
        assertTrue(proposal.note.contains("No code has been generated"))
    }

    @Test fun toolMustHaveBoundedGoalAndDeclaredCapabilities() {
        val emptyGoalRejected = runCatching {
            CapriToolbox // prove ordinary app code is available in this test module
            CapriToolBuilder.propose(request().copy(goal = " "))
        }.isFailure
        assertTrue(emptyGoalRejected)
        assertTrue(runCatching {
            CapriToolBuilder.propose(request().copy(requestedCapabilities = emptySet()))
        }.isFailure)
    }

    @Test fun installRequiresPassingTestsAndExplicitApproval() {
        val proposal = CapriToolBuilder.propose(request())
        assertTrue(runCatching {
            CapriToolBuilder.approveForInstall(proposal, setOf("files.read"), true)
        }.isFailure)
        val implemented = CapriToolBuilder.recordImplementation(proposal, "build://tool/1")
        val tested = CapriToolBuilder.recordPassingTests(implemented, "test://report/1")
        assertTrue(runCatching {
            CapriToolBuilder.approveForInstall(tested, setOf("files.read"), false)
        }.isFailure)
        val approved = CapriToolBuilder.approveForInstall(tested, setOf("files.read"), true)
        assertEquals(ToolBuildStage.APPROVED_FOR_INSTALL, approved.stage)
        assertEquals(ToolBuildStage.INSTALLED, CapriToolBuilder.markInstalled(approved).stage)
    }

    @Test fun missingCapabilitiesAreRejectedButOwnerCanApproveAnyDeclaredRisk() {
        val proposal = CapriToolBuilder.propose(request(capabilities = setOf("files.read", "network.fetch")))
        val tested = CapriToolBuilder.recordPassingTests(
            CapriToolBuilder.recordImplementation(proposal, "build://tool/2"),
            "test://report/2"
        )
        assertTrue(runCatching {
            CapriToolBuilder.approveForInstall(tested, setOf("files.read"), true)
        }.isFailure)

        val risky = CapriToolBuilder.propose(request(ToolRisk.PRIVILEGED_OR_DESTRUCTIVE))
        val riskyTested = CapriToolBuilder.recordPassingTests(
            CapriToolBuilder.recordImplementation(risky, "build://tool/3"),
            "test://report/3"
        )
        assertTrue(runCatching {
            CapriToolBuilder.approveForInstall(riskyTested, setOf("files.read"), false)
        }.isFailure)
        val ownerApproved = CapriToolBuilder.approveForInstall(riskyTested, setOf("files.read"), true)
        assertEquals(ToolBuildStage.APPROVED_FOR_INSTALL, ownerApproved.stage)
        assertTrue(ownerApproved.note.contains("PRIVILEGED_OR_DESTRUCTIVE"))
    }
}
