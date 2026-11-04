package dev.capri.companion

import org.json.JSONObject

/**
 * Validated, platform-light description of Capri's anime-frame asset pack.
 * Paths are relative to app/src/main/assets/capri/avatar.
 */
data class CapriAvatarAssetManifest(
    val framesByState: Map<CapriAvatarState, List<String>>
) {
    fun framesFor(state: CapriAvatarState): List<String> =
        framesByState[state].orEmpty().ifEmpty { framesByState[CapriAvatarState.IDLE].orEmpty() }

    companion object {
        fun parse(json: String): CapriAvatarAssetManifest {
            val root = JSONObject(json)
            require(root.optInt("version", -1) == 1) { "Unsupported Capri avatar manifest version" }
            val states = root.optJSONObject("states")
                ?: return CapriAvatarAssetManifest(emptyMap())
            val parsed = linkedMapOf<CapriAvatarState, List<String>>()
            CapriAvatarState.values().forEach { state ->
                val entries = states.optJSONArray(state.name) ?: return@forEach
                val paths = buildList {
                    for (index in 0 until entries.length()) {
                        val path = entries.optString(index, "")
                        if (path.startsWith("frames/") && !path.contains("..") && !path.startsWith("/")) {
                            add(path)
                        }
                    }
                }
                if (paths.isNotEmpty()) parsed[state] = paths
            }
            return CapriAvatarAssetManifest(parsed)
        }
    }
}
