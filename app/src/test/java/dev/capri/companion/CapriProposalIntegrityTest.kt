package dev.capri.companion

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CapriProposalIntegrityTest {
    private fun validProposal(): JSONObject = JSONObject()
        .put("proposal_id", "5f0f0f0f-0f0f-4f0f-8f0f-0f0f0f0f0f0f")
        .put("content_hash", "fcfc34982f2f50d713df58544acddca5286394463972effc74af7f027f99cff6")
        .put("status", "pending_owner_review")
        .put("created_at", 1000.0)
        .put("updated_at", 1000.0)
        .put("approval", "not_granted")
        .put("execution", "not_available")
        .put("integrity_verified", true)
        .put("title", "Safe proposal")
        .put("summary", "A small test")
        .put("rationale", "Improve validation")
        .put("patch", "diff --git a/A.kt b/A.kt\n+safe")
        .put("affected_files", org.json.JSONArray().put("app/src/A.kt"))
        .put("evidence", org.json.JSONArray().put("https://example.com/reference"))
        .put("risk", "Low")
        .put("rollback", "Revert this change")

    @Test fun acceptsMatchingPythonCanonicalSha256() {
        assertEquals(
            "fcfc34982f2f50d713df58544acddca5286394463972effc74af7f027f99cff6",
            CapriProposalIntegrity.verify(validProposal())
        )
    }

    @Test fun matchesPythonHashForUnicodeAndControlCharacters() {
        val proposal = JSONObject()
            .put("proposal_id", "5f0f0f0f-0f0f-4f0f-8f0f-0f0f0f0f0f0f")
            .put("content_hash", "582073f4746ed7a76b778ad0a07f7de148c1013b731012956640b901139b2f54")
            .put("status", "pending_owner_review")
            .put("created_at", 1000.0)
            .put("updated_at", 1000.0)
            .put("approval", "not_granted")
            .put("execution", "not_available")
            .put("integrity_verified", true)
            .put("title", "安全 🔧")
            .put("summary", "Résumé")
            .put("rationale", "Line one\nline two\tend")
            .put("patch", "diff\\n+emoji 🚀")
            .put("affected_files", org.json.JSONArray().put("src/Safe.kt"))
            .put("evidence", org.json.JSONArray())
            .put("risk", "Low")
            .put("rollback", "Undo")
        assertEquals(
            "582073f4746ed7a76b778ad0a07f7de148c1013b731012956640b901139b2f54",
            CapriProposalIntegrity.verify(proposal)
        )
    }

    @Test fun rejectsChangedPatchEvenWhenGatewayFlagClaimsVerified() {
        val changed = validProposal().put("patch", "diff --git a/A.kt b/A.kt\n+different")
        assertThrows(IllegalArgumentException::class.java) {
            CapriProposalIntegrity.verify(changed)
        }
    }

    @Test fun rejectsUnexpectedBodyFields() {
        assertThrows(IllegalArgumentException::class.java) {
            CapriProposalIntegrity.verify(validProposal().put("apply_now", true))
        }
    }

    @Test fun rejectsUnsafeAffectedPaths() {
        val unsafe = validProposal()
            .put("affected_files", org.json.JSONArray().put("../secrets.txt"))
        assertThrows(IllegalArgumentException::class.java) {
            CapriProposalIntegrity.verify(unsafe)
        }
    }
}
