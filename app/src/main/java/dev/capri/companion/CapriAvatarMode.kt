package dev.capri.companion

/**
 * User-selectable adult Capri presentation presets.
 * NSFW is restricted to non-explicit adult presentation in this build.
 */
enum class CapriAvatarMode(val label: String) {
    NORMAL("Normal"),
    MAID("Maid"),
    CAT("Cat"),
    NSFW("NSFW")
}

data class CapriAvatarModeSettings(
    val mode: CapriAvatarMode = CapriAvatarMode.NORMAL,
    val adultVariantConfirmed: Boolean = true
) {
    init {
        require(adultVariantConfirmed || mode != CapriAvatarMode.NSFW) {
            "NSFW mode requires the explicitly adult Capri variant."
        }
    }
}

/**
 * Optional non-sexual autonomous avatar performance. This is deliberately
 * distinct from sexual self-stimulation or explicit sexual animation.
 */
data class CapriPrivatePerformanceSettings(
    val enabled: Boolean = false,
    val requiredLibidoLevel: Int = 5
) {
    init {
        require(requiredLibidoLevel == 5)
    }

    fun mayRun(currentLibidoLevel: Int, avatarAvailable: Boolean, userEnabled: Boolean): Boolean =
        enabled && userEnabled && currentLibidoLevel == requiredLibidoLevel && avatarAvailable
}
