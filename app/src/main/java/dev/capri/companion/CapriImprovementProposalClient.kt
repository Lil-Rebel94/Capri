package dev.capri.companion

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal data class CapriImprovementProposalSummary(
    val proposalId: String,
    val title: String,
    val summary: String,
    val status: String,
    val contentHash: String
)

internal data class CapriImprovementProposal(
    val proposalId: String,
    val title: String,
    val summary: String,
    val rationale: String,
    val patch: String,
    val affectedFiles: List<String>,
    val evidence: List<String>,
    val risk: String,
    val rollback: String,
    val status: String,
    val contentHash: String
)

/**
 * Read-only HTTPS client for inert owner-review proposals.
 * It never creates, changes, approves, or applies a proposal.
 */
internal object CapriImprovementProposalClient {
    private const val MAX_RESPONSE_BYTES = 512 * 1024
 
    fun list(endpoint: String, token: String): Result<List<CapriImprovementProposalSummary>> =
        request(endpoint, token, "/v1/improvement-proposals?limit=10").mapCatching { body ->
            val root = JSONObject(body)
            require(root.optBoolean("approval_available", false).not())
            require(root.optBoolean("patch_application_available", false).not())
            val rows = root.getJSONArray("proposals")
            require(rows.length() <= 10)
            buildList {
                for (index in 0 until rows.length()) {
                    val item = rows.getJSONObject(index)
                    requireVerified(item)
                    val verifiedHash = CapriProposalIntegrity.verify(item)
                    add(
                        CapriImprovementProposalSummary(
                            proposalId = item.getString("proposal_id").also(::requireId),
                            title = item.getString("title").take(160),
                            summary = item.getString("summary").take(2000),
                            status = item.getString("status").also(::requireStatus),
                            contentHash = verifiedHash
                        )
                    )
                }
            }
        }

    fun read(endpoint: String, token: String, proposalId: String): Result<CapriImprovementProposal> {
        requireId(proposalId)
        return request(endpoint, token, "/v1/improvement-proposals/$proposalId").mapCatching { body ->
            val item = JSONObject(body)
            requireVerified(item)
            val verifiedHash = CapriProposalIntegrity.verify(item)
            val returnedId = item.getString("proposal_id").also(::requireId)
            require(returnedId.equals(proposalId, ignoreCase = true)) { "Gateway returned a different proposal." }
            val files = item.getJSONArray("affected_files").toStringList(20, 240)
            val evidence = item.getJSONArray("evidence").toStringList(20, 1000)
            val patch = item.getString("patch")
            require(patch.isNotBlank() && patch.length <= 40_000)
            require(files.isNotEmpty() && files.distinct().size == files.size)
            CapriImprovementProposal(
                proposalId = item.getString("proposal_id").also(::requireId),
                title = item.getString("title"),
                summary = item.getString("summary"),
                rationale = item.getString("rationale"),
                patch = patch,
                affectedFiles = files,
                evidence = evidence,
                risk = item.getString("risk"),
                rollback = item.getString("rollback"),
                status = item.getString("status").also(::requireStatus),
                contentHash = verifiedHash
            )
        }
    }

    private fun request(endpoint: String, token: String, path: String): Result<String> = runCatching {
        require(token.isNotBlank()) { "A saved gateway token is required." }
        val uri = java.net.URI(CapriGatewayUrl.base(endpoint) + path)
        require(uri.scheme.equals("https", true) && !uri.host.isNullOrBlank()) {
            "A valid HTTPS gateway address is required."
        }
        val connection = (URL(uri.toASCIIString()).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 10_000
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                connection.errorStream?.use { readBounded(it, 4096) }
                error("Proposal gateway returned HTTP $code.")
            }
            connection.inputStream.use { readBounded(it, MAX_RESPONSE_BYTES) }
        } finally {
            connection.disconnect()
        }
    }

    private fun readBounded(stream: java.io.InputStream, limit: Int): String {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            require(output.size() + count <= limit) { "Proposal response exceeded its size limit." }
            output.write(buffer, 0, count)
        }
        return String(output.toByteArray(), Charsets.UTF_8)
    }

    private fun requireVerified(item: JSONObject) {
        require(item.optBoolean("integrity_verified", false)) { "Proposal integrity was not verified by the gateway." }
        require(item.optString("approval") == "not_granted")
        require(item.optString("execution") == "not_available")
    }

    private fun requireId(value: String) {
        val canonical = runCatching { java.util.UUID.fromString(value).toString() }.getOrNull()
        require(canonical != null && canonical.equals(value, ignoreCase = true)) { "Invalid proposal identifier." }
    }

     private fun requireStatus(value: String) {
        require(value in setOf("pending_owner_review", "declined", "deferred", "withdrawn")) {
            "Unknown proposal state."
        }
    }

    private fun JSONArray.toStringList(maxItems: Int, maxLength: Int): List<String> {
        require(length() <= maxItems)
        return buildList {
            for (index in 0 until length()) {
                val value = getString(index)
                require(value.isNotBlank() && value.length <= maxLength)
                add(value)
            }
        }
    }
}
