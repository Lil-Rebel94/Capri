package dev.capri.companion

import org.json.JSONObject

/**
 * Validated description of Capri's anime-frame asset pack.
 * Paths are relative to app/src/main/assets/capri/avatar.
 *
 * Version 1 stores the NORMAL frame set under "states". Version 2 adds
 * independent frame sets under "modes", so an unavailable outfit never
 * silently displays the wrong appearance.
 */
data class CapriAvatarAssetManifest(
    val framesByMode: Map<CapriAvatarMode, Map<CapriAvatarState, List<String>>>
) {
    fun framesFor(state: CapriAvatarState, mode: CapriAvatarMode): List<String> {
        val modeFrames = framesByMode[mode].orEmpty()
        val exact = modeFrames[state].orEmpty()
        if (exact.isNotEmpty()) return exact
        val idle = modeFrames[CapriAvatarState.IDLE].orEmpty()
        if (idle.isNotEmpty()) return idle
        // Only NORMAL may fall back to the legacy/base frame set.
        return if (mode == CapriAvatarMode.NORMAL) {
            framesByMode[CapriAvatarMode.NORMAL]?.get(CapriAvatarState.IDLE).orEmpty()
        } else {
            emptyList()
        }
    }

    companion object {
        fun parse(json: String): CapriAvatarAssetManifest {
            val root = JSONObject(json)
            val version = root.optInt("version", -1)
            require(version in 1..2) { "Unsupported Capri avatar manifest version" }

            val parsed = linkedMapOf<CapriAvatarMode, Map<CapriAvatarState, List<String>>>()
            val normalStates = parseStates(root.optJSONObject("states"))
            if (normalStates.isNotEmpty()) parsed[CapriAvatarMode.NORMAL] = normalStates

            if (version >= 2) {
                val modes = root.optJSONObject("modes")
                CapriAvatarMode.values().forEach { mode ->
                    val modeObject = modes?.optJSONObject(mode.name) ?: return@forEach
                    val modeStates = parseStates(modeObject)
                    if (modeStates.isNotEmpty()) parsed[mode] = modeStates
                }
            }
            return CapriAvatarAssetManifest(parsed)
        }

        private fun parseStates(states: JSONObject?): Map<CapriAvatarState, List<String>> {
            if (states == null) return emptyMap()
            val parsed = linkedMapOf<CapriAvatarState, List<String>>()
            CapriAvatarState.values().forEach { state ->
                val entries = states.optJSONArray(state.name) ?: return@forEach
                val paths = buildList {
                    for (index in 0 until entries.length()) {
                        val path = entries.optString(index, "")
                        if (path.startsWith("frames/") &&
                            !path.contains("..") &&
                            !path.startsWith("/") &&
                            path.length <= 180
                        ) {
                            add(path)
                        }
                    }
                }
                if (paths.isNotEmpty()) parsed[state] = paths
            }
            return parsed
        }
    }
}
