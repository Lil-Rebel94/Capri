package dev.capri.companion

/**
 * User-owned customization settings for the adult Capri avatar variant.
 *
 * This is configuration only: it does not create, bundle, or imply the
 * existence of artwork, a skeletal rig, or a working outfit renderer.
 */
enum class CapriAvatarOutfit {
    BASE,
    MAID,
    CAT
}

enum class CapriAvatarCoverage {
    CLOTHED,
    NUDE
}

data class CapriAvatarBodyStyle(
    val bustLabel: String = "42G-style",
    val bustEmphasis: Float = 1.0f,
    val liftEmphasis: Float = 1.0f,
    val hipEmphasis: Float = 1.0f,
    val thighEmphasis: Float = 1.0f,
    val thighGapEmphasis: Float = 0.65f
) {
    init {
        require(bustLabel.isNotBlank())
        require(bustEmphasis in 0f..1.5f)
        require(liftEmphasis in 0f..1.5f)
        require(hipEmphasis in 0f..1.5f)
        require(thighEmphasis in 0f..1.5f)
        require(thighGapEmphasis in 0f..1.5f)
    }

    companion object {
        val USER_REQUESTED = CapriAvatarBodyStyle()
    }
}

data class CapriAvatarCustomization(
    val isAdultVariant: Boolean = true,
    val outfit: CapriAvatarOutfit = CapriAvatarOutfit.BASE,
    val coverage: CapriAvatarCoverage = CapriAvatarCoverage.CLOTHED,
    val bodyStyle: CapriAvatarBodyStyle = CapriAvatarBodyStyle.USER_REQUESTED
) {
    init {
        require(isAdultVariant || coverage != CapriAvatarCoverage.NUDE) {
            "Nude presentation is only available for the explicitly adult avatar variant."
        }
    }
}
