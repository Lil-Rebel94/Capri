package dev.capri.companion

import org.json.JSONObject

/**
 * Validated description of Capri's temporary portrait images and animated
 * frame packs. Paths are relative to app/src/main/assets/capri/avatar.
 */
data class CapriAvatarAssetManifest(
    val framesByMode: Map<CapriAvatarMode, Map<CapriAvatarState, List<String>>>,
    val portraitsByMode: Map<CapriAvatarMode, String>
) {
    fun framesFor(state: CapriAvatarState, mode: CapriAvatarMode): List<String> {
        val modeFrames = framesByMode[mode].orEmpty()
        val exact = modeFrames[state].orEmpty()
        if (exact.isNotEmpty()) return exact
        val idle = modeFrames[CapriAvatarState.IDLE].orEmpty()
        if (idle.isNotEmpty()) return idle
        return if (mode == CapriAvatarMode.NORMAL) {
            framesByMode[CapriAvatarMode.NORMAL]?.get(CapriAvatarState.IDLE).orEmpty()
        } else emptyList()
    }

    fun portraitFor(mode: CapriAvatarMode): String? = portraitsByMode[mode]

    companion object {
        fun parse(json: String): CapriAvatarAssetManifest {
            val root = JSONObject(json)
            val version = root.optInt("version", -1)
            require(version in 1..2) { "Unsupported Capri avatar manifest version" }

            val frames = linkedMapOf<CapriAvatarMode, Map<CapriAvatarState, List<String>>>()
            val portraits = linkedMapOf<CapriAvatarMode, String>()
            val normalStates = parseStates(root.optJSONObject("states"))
            if (normalStates.isNotEmpty()) frames[CapriAvatarMode.NORMAL] = normalStates
            validPortrait(root.optString("portrait", ""))?.let {
                portraits[CapriAvatarMode.NORMAL] = it
            }

            if (version >= 2) {
                val modes = root.optJSONObject("modes")
                CapriAvatarMode.values().forEach { mode ->
                    val modeObject = modes?.optJSONObject(mode.name) ?: return@forEach
                    val modeStates = parseStates(modeObject)
                    if (modeStates.isNotEmpty()) frames[mode] = modeStates
                    validPortrait(modeObject.optString("portrait", ""))?.let {
                        portraits[mode] = it
                    }
                }
            }
            return CapriAvatarAssetManifest(frames, portraits)
        }

        private fun parseStates(states: JSONObject?): Map<CapriAvatarState, List<String>> {
            if (states == null) return emptyMap()
            val parsed = linkedMapOf<CapriAvatarState, List<String>>()
            CapriAvatarState.values().forEach { state ->
                val entries = states.optJSONArray(state.name) ?: return@forEach
                val paths = buildList {
                    for (index in 0 until entries.length()) {
                        val path = entries.optString(index, "")
                        if (validAssetPath(path, "frames/")) add(path)
                    }
                }
                if (paths.isNotEmpty()) parsed[state] = paths
            }
            return parsed
        }

        private fun validPortrait(path: String): String? =
            path.takeIf { validAssetPath(it, "portraits/") }

        private fun validAssetPath(path: String, requiredPrefix: String): Boolean =
            path.startsWith(requiredPrefix) &&
                !path.contains("..") &&
                !path.startsWith("/") &&
                path.length <= 180 &&
                path.substringAfterLast('/').contains('.')
    }
}
