package dev.voicejournal.domain.model

enum class AppLockMode {
    NONE,
    BIOMETRIC,
    CUSTOM_PIN
}

enum class TimeFormat {
    SYSTEM_DEFAULT,
    TWELVE_HOUR,
    TWENTY_FOUR_HOUR
}

enum class StartOfWeek {
    SYSTEM_DEFAULT,
    MONDAY,
    SUNDAY
}

sealed interface ModelDownloadState {
    data object Idle : ModelDownloadState
    data class Downloading(val progress: Float) : ModelDownloadState
    data object Downloaded : ModelDownloadState
    data class Error(val message: String) : ModelDownloadState
}

@androidx.compose.runtime.Immutable
data class NavigationBarConfig(
    val isGlassEnabled: Boolean = DEFAULT_GLASS_ENABLED,
    val glassOpacityPercent: Int = DEFAULT_GLASS_OPACITY,
    val isRoundGlass: Boolean = DEFAULT_ROUND_GLASS,
    val isGlassEdgeEnabled: Boolean = DEFAULT_GLASS_EDGE,
    val bottomMarginDp: Int = DEFAULT_BOTTOM_MARGIN_DP,
    val heightPercent: Int = DEFAULT_HEIGHT_PERCENT,
    val maxWidthPercent: Int = DEFAULT_MAX_WIDTH_PERCENT,
    val buttonSpacingDp: Int = DEFAULT_BUTTON_SPACING_DP,
    val disableAutoHide: Boolean = DEFAULT_DISABLE_AUTO_HIDE,
    val enableTabSwipe: Boolean = DEFAULT_TAB_SWIPE_ENABLED
) {
    companion object {
        const val DEFAULT_GLASS_ENABLED = true
        const val DEFAULT_GLASS_OPACITY = 70
        const val DEFAULT_ROUND_GLASS = true
        const val DEFAULT_GLASS_EDGE = true
        const val DEFAULT_BOTTOM_MARGIN_DP = 5
        const val DEFAULT_HEIGHT_PERCENT = 100
        const val DEFAULT_MAX_WIDTH_PERCENT = 100
        const val DEFAULT_BUTTON_SPACING_DP = 20
        const val DEFAULT_DISABLE_AUTO_HIDE = false
        const val DEFAULT_TAB_SWIPE_ENABLED = true
    }
}

val LocalNavigationBarConfig = androidx.compose.runtime.staticCompositionLocalOf { NavigationBarConfig() }
