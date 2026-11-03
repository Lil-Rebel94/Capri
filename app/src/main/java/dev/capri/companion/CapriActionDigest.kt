package dev.capri.companion

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.MessageDigest

/**
 * Stable, unambiguous representation of the complete request shown to the owner.
 *
 * Each UTF-8 field is length-prefixed, so delimiter characters inside user text
 * cannot create collisions between different field combinations. The resulting
 * SHA-256 digest is intended to be signed by a per-request Keystore key after
 * successful strong-biometric authentication.
 *
 * This digest alone is not an authorization proof. The caller must verify a
 * Keystore-backed signature and consume the proof exactly once.
 */
object CapriActionDigest {
    fun canonicalBytes(request: CapriOwnerApprovalRequest): ByteArray {
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).use { output ->
            output.writeInt(FORMAT_VERSION)
            writeField(output, request.requestId)
            writeField(output, request.resource)
            writeField(output, request.operation.name)
            writeField(output, request.rationale)
            writeField(output, request.scope)
            writeField(output, request.riskSummary)
            output.writeLong(request.createdAtEpochMillis)
            writeField(output, request.detailText)
            writeField(output, request.contentHash)
        }
        return buffer.toByteArray()
    }

    fun sha256(request: CapriOwnerApprovalRequest): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(canonicalBytes(request))

    private fun writeField(output: DataOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        output.writeInt(bytes.size)
        output.write(bytes)
    }

    private const val FORMAT_VERSION = 2
}
