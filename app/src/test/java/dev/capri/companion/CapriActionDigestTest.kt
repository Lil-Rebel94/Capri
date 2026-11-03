package dev.capri.companion

import org.junit.Assert.*
import org.junit.Test
import java.security.MessageDigest

class CapriActionDigestTest {
    private val request = CapriOwnerApprovalRequest(
        requestId = "request_0001",
        resource = "USB device 1234:5678",
        operation = CapriOwnerOperation.USE,
        rationale = "Inspect supported device interfaces",
        scope = "Read descriptors only",
        riskSummary = "Read-only device inspection",
        createdAtEpochMillis = 100L
    )

    @Test fun digestIsDeterministic() {
        assertArrayEquals(
            CapriActionDigest.sha256(request),
            CapriActionDigest.sha256(request.copy())
        )
        assertEquals(32, CapriActionDigest.sha256(request).size)
    }

    @Test fun everyOwnerVisibleFieldIsBoundIntoDigest() {
        val variants = listOf(
            request.copy(requestId = "request_0002"),
            request.copy(resource = "USB device 9999:0001"),
            request.copy(operation = CapriOwnerOperation.MODIFY),
            request.copy(rationale = "Different reason"),
            request.copy(scope = "Read and write descriptors"),
            request.copy(riskSummary = "Potential device changes"),
            request.copy(createdAtEpochMillis = 101L),
            request.copy(detailText = "diff --git a/A.kt b/A.kt"),
            request.copy(contentHash = "a".repeat(64))
        )
        val original = CapriActionDigest.sha256(request)
        variants.forEach { changed ->
            assertFalse(MessageDigest.isEqual(original, CapriActionDigest.sha256(changed)))
        }
    }

    @Test fun fieldBoundariesAndUnicodeAreUnambiguous() {
        val first = request.copy(
            resource = "a|b",
            rationale = "c"
        )
        val second = request.copy(
            resource = "a",
            rationale = "b|c"
        )
        assertFalse(
            MessageDigest.isEqual(
                CapriActionDigest.sha256(first),
                CapriActionDigest.sha256(second)
            )
        )
        val unicode = request.copy(rationale = "Inspect 🔐 日本語")
        assertEquals(32, CapriActionDigest.sha256(unicode).size)
    }
}
