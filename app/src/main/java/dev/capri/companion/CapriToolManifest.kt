package dev.capri.companion

import org.json.JSONArray
import org.json.JSONObject

/**
 * Versioned metadata for a future installable Capri extension.
 * This is a manifest/validation layer only: it never loads or executes code.
 */
data class CapriToolManifest(
    val id: String,
    val version: Int,
    val displayName: String,
    val description: String,
    val entryPoint: String,
    val requestedCapabilities: Set<String>,
    val risk: ToolRisk,
    val networkRequired: Boolean,
    val artifactSha256: String
) {
    fun validate(): List<String> = buildList {
        if (!id.matches(Regex("[a-z][a-z0-9_]{2,63}"))) add("Invalid tool id.")
        if (version < 1) add("Version must be positive.")
        if (displayName.isBlank() || displayName.length > 80) add("Display name must be 1–80 characters.")
        if (description.isBlank() || description.length > 2_000) add("Description must be 1–2000 characters.")
        if (!entryPoint.matches(Regex("[A-Za-z][A-Za-z0-9_.]{2,127}"))) add("Invalid entry-point identifier.")
        if (requestedCapabilities.isEmpty()) add("At least one capability must be declared.")
        if (requestedCapabilities.size > 32) add("At most 32 capabilities may be requested.")
        if (requestedCapabilities.any { !it.matches(Regex("[a-z][a-z0-9_.-]{1,63}")) }) {
            add("A capability identifier is invalid.")
        }
        if (!artifactSha256.matches(Regex("[a-fA-F0-9]{64}"))) add("Artifact SHA-256 must be 64 hexadecimal characters.")
        if (risk == ToolRisk.PRIVILEGED_OR_DESTRUCTIVE) {
            add("Privileged/destructive tools cannot be installed through the generic extension path.")
        }
        if (networkRequired && "network.fetch" !in requestedCapabilities &&
            "network.request" !in requestedCapabilities) {
            add("Network use requires an explicit network capability.")
        }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("schema_version", SCHEMA_VERSION)
        put("id", id)
        put("version", version)
        put("display_name", displayName)
        put("description", description)
        put("entry_point", entryPoint)
        put("requested_capabilities", JSONArray().apply {
            requestedCapabilities.sorted().forEach(::put)
        })
        put("risk", risk.name)
        put("network_required", networkRequired)
        put("artifact_sha256", artifactSha256.lowercase())
    }

    companion object {
        const val SCHEMA_VERSION = 1

        fun fromJson(json: JSONObject): CapriToolManifest {
            require(json.optInt("schema_version", -1) == SCHEMA_VERSION) {
                "Unsupported tool manifest schema."
            }
            val risk = runCatching { ToolRisk.valueOf(json.getString("risk")) }
                .getOrElse { throw IllegalArgumentException("Unknown tool risk.", it) }
            val capabilitiesJson = json.getJSONArray("requested_capabilities")
            require(capabilitiesJson.length() <= 32) { "Too many requested capabilities." }
            val capabilities = buildSet {
                for (index in 0 until capabilitiesJson.length()) {
                    add(capabilitiesJson.getString(index))
                }
            }
            require(capabilities.size == capabilitiesJson.length()) {
                "Duplicate capability identifiers are not allowed."
            }
            val manifest = CapriToolManifest(
                id = json.getString("id"),
                version = json.getInt("version"),
                displayName = json.getString("display_name"),
                description = json.getString("description"),
                entryPoint = json.getString("entry_point"),
                requestedCapabilities = capabilities,
                risk = risk,
                networkRequired = json.getBoolean("network_required"),
                artifactSha256 = json.getString("artifact_sha256")
            )
            val problems = manifest.validate()
            require(problems.isEmpty()) { problems.joinToString(" ") }
            return manifest
        }
    }
}
