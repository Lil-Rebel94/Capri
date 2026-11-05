package dev.capri.companion

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Recomputes the gateway's canonical proposal fingerprint on-device.
 * The gateway flag is metadata, not the sole integrity check.
 */
internal object CapriProposalIntegrity {
    private val bodyKeys = setOf(
        "title", "summary", "rationale", "patch",
        "affected_files", "evidence", "risk", "rollback"
    )
    private val metadataKeys = setOf(
        "proposal_id", "content_hash", "status", "created_at", "updated_at",
        "approval", "execution", "integrity_verified"
    )
    private val pathPattern = Regex("[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)*")

    fun verify(item: JSONObject): String {
        val keys = item.keys().asSequence().toSet()
        require(keys == bodyKeys + metadataKeys) {
            "Proposal has missing or unexpected fields."
        }

        val title = item.strictString("title")
        val summary = item.strictString("summary")
        val rationale = item.strictString("rationale")
        val patch = item.strictString("patch")
        val risk = item.strictString("risk")
        val rollback = item.strictString("rollback")
        val files = item.getJSONArray("affected_files").readStrings(1, 20, 240)
        val evidence = item.getJSONArray("evidence").readStrings(0, 20, 1000)

        require(title.isNotBlank() && title.length <= 160)
        require(summary.isNotBlank() && summary.length <= 2000)
        require(rationale.isNotBlank() && rationale.length <= 4000)
        require(patch.isNotBlank() && patch.length <= 40_000)
        require(risk.isNotBlank() && risk.length <= 3000)
        require(rollback.isNotBlank() && rollback.length <= 3000)
        require(files.distinct().size == files.size)
        require(files.all { pathPattern.matches(it) && it.split('/').none { part -> part == "." || part == ".." } })

        val canonical = buildString {
            append('{')
            append(quote("affected_files")).append(':').append(stringArray(files)).append(',')
            append(quote("evidence")).append(':').append(stringArray(evidence)).append(',')
            append(quote("patch")).append(':').append(quote(patch)).append(',')
            append(quote("rationale")).append(':').append(quote(rationale)).append(',')
            append(quote("risk")).append(':').append(quote(risk)).append(',')
            append(quote("rollback")).append(':').append(quote(rollback)).append(',')
            append(quote("summary")).append(':').append(quote(summary)).append(',')
            append(quote("title")).append(':').append(quote(title))
            append('}')
        }
        val actual = sha256(canonical)
        val expected = item.strictString("content_hash")
        require(expected.matches(Regex("[0-9a-f]{64}")) && expected == actual) {
            "Proposal content does not match its SHA-256 fingerprint."
        }
        return actual
    }

    private fun JSONObject.strictString(key: String): String =
        get(key) as? String ?: error("Proposal field '$key' must be a string.")

    private fun JSONArray.readStrings(min: Int, max: Int, maxLength: Int): List<String> {
        val source = this
        require(source.length() in min..max)
        return buildList {
            for (index in 0 until source.length()) {
                val value = source.get(index) as? String
                    ?: error("Proposal arrays must contain only strings.")
                require(value.isNotBlank() && value.length <= maxLength)
                add(value)
            }
        }
    }

    private fun stringArray(values: List<String>): String =
        values.joinToString(prefix = "[", postfix = "]", separator = ",") { quote(it) }

    /** Matches Python json.dumps(..., ensure_ascii=False, separators=(',', ':')). */
    private fun quote(value: String): String = buildString {
        append('"')
        var index = 0
        while (index < value.length) {
            val ch = value[index]
            when {
                ch == '"' -> append("\\\"")
                ch == '\\' -> append("\\\\")
                ch == '\b' -> append("\\b")
                ch == '\u000c' -> append("\\f")
                ch == '\n' -> append("\\n")
                ch == '\r' -> append("\\r")
                ch == '\t' -> append("\\t")
                ch.code < 0x20 -> append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                Character.isHighSurrogate(ch) -> {
                    require(index + 1 < value.length && Character.isLowSurrogate(value[index + 1])) {
                        "Proposal contains malformed Unicode."
                    }
                    append(ch).append(value[index + 1])
                    index++
                }
                Character.isLowSurrogate(ch) -> error("Proposal contains malformed Unicode.")
                else -> append(ch)
            }
            index++
        }
        append('"')
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}
