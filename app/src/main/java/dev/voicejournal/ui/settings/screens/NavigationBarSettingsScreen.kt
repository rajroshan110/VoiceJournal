package dev.voicejournal.ui.settings.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.voicejournal.domain.model.NavigationBarConfig
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.navigation.BottomNavBar
import dev.voicejournal.ui.navigation.LocalHazeState
import dev.voicejournal.ui.navigation.calculateVisibleNavButtonCount
import dev.voicejournal.ui.settings.SettingsUiState
import dev.voicejournal.ui.settings.SettingsViewModel
import dev.voicejournal.ui.settings.components.settingHighlight
import kotlin.math.roundToInt

@Composable
fun NavigationBarSettingsScreen(
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val config = uiState.navigationBarConfig
    val glassEnabled = config.isGlassEnabled

    var showOpacityDialog by remember { mutableStateOf(false) }
    var showBottomMarginDialog by remember { mutableStateOf(false) }
    var showSizeDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Enable glass navigation bar
        NavBarToggleCard(
            title = "Enable glass navigation bar",
            subtitle = "Shows the navigation bar as a floating, rounded, translucent capsule. Disable for the standard docked navigation bar",
            checked = config.isGlassEnabled,
            enabled = true,
            onCheckedChange = { viewModel.setNavBarGlassEnabled(it) },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "nav_bar_glass_enabled")
        )

        // 2. Glass opacity
        val opacityBaseSubtitle = "Adjust the transparency level of the glass navigation bar (0 is transparent, 100 is opaque)"
        val opacitySubtitle = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            "$opacityBaseSubtitle\nBackdrop blur requires Android 12+; translucent frosted style is used on this device."
        } else {
            opacityBaseSubtitle
        }
        NavBarValueCard(
            title = "Glass opacity",
            subtitle = opacitySubtitle,
            valueText = "${config.glassOpacityPercent}%",
            enabled = glassEnabled,
            onClick = { showOpacityDialog = true },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "nav_bar_glass_opacity")
        )

        // 3. Round glass navigation bar
        NavBarToggleCard(
            title = "Round glass navigation bar",
            subtitle = "Gives the glass navigation bar round ends, instead of rounded corners",
            checked = config.isRoundGlass,
            enabled = glassEnabled,
            onCheckedChange = { viewModel.setNavBarRoundGlass(it) },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "nav_bar_round_glass")
        )

        // 4. Glass navigation bar edge
        NavBarToggleCard(
            title = "Glass navigation bar edge",
            subtitle = "Draws the light edge around the glass navigation bar",
            checked = config.isGlassEdgeEnabled,
            enabled = glassEnabled,
            onCheckedChange = { viewModel.setNavBarGlassEdgeEnabled(it) },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "nav_bar_glass_edge")
        )

        // 5. Glass navigation bar bottom margin
        NavBarValueCard(
            title = "Glass navigation bar bottom margin",
            subtitle = "Adjust the space between the glass navigation bar and the bottom of the screen or the system navigation",
            valueText = "${config.bottomMarginDp} dp",
            enabled = glassEnabled,
            onClick = { showBottomMarginDialog = true },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "nav_bar_bottom_margin")
        )

        // 6. Glass navigation bar size
        NavBarValueCard(
            title = "Glass navigation bar size",
            subtitle = "Adjust the height, the width and the button spacing of the glass navigation bar, with a preview. Buttons that do not fit in the width of the screen are hidden",
            valueText = "${config.heightPercent}% · ${config.maxWidthPercent}%",
            enabled = glassEnabled,
            onClick = { showSizeDialog = true },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "nav_bar_size")
        )

        // 7. Disable auto-hiding navigation bar
        NavBarToggleCard(
            title = "Disable auto-hiding navigation bar",
            subtitle = "Keeps the navigation bar visible while scrolling",
            checked = config.disableAutoHide,
            enabled = true,
            onCheckedChange = { viewModel.setNavBarDisableAutoHide(it) },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "nav_bar_disable_auto_hide")
        )

        // 8. Swipe to switch tabs
        NavBarToggleCard(
            title = "Swipe to switch tabs",
            subtitle = "Swipe horizontally across tabs or glide along the navigation bar without affecting the side menu",
            checked = config.enableTabSwipe,
            enabled = true,
            onCheckedChange = { viewModel.setNavBarTabSwipeEnabled(it) },
            modifier = Modifier.settingHighlight(uiState.highlightedSettingKey == "nav_bar_tab_swipe_enabled")
        )
    }

    if (showOpacityDialog) {
        SingleSliderSettingDialog(
            title = "Glass opacity",
            initialValue = config.glassOpacityPercent,
            defaultValue = NavigationBarConfig.DEFAULT_GLASS_OPACITY,
            valueRange = 0..100,
            unitSuffix = "%",
            previewConfigBuilder = { opacity -> config.copy(glassOpacityPercent = opacity, bottomMarginDp = 0) },
            onDismiss = { showOpacityDialog = false },
            onConfirm = { newValue ->
                viewModel.setNavBarGlassOpacity(newValue)
                showOpacityDialog = false
            }
        )
    }

    if (showBottomMarginDialog) {
        SingleSliderSettingDialog(
            title = "Glass navigation bar bottom margin",
            initialValue = config.bottomMarginDp,
            defaultValue = NavigationBarConfig.DEFAULT_BOTTOM_MARGIN_DP,
            valueRange = 0..50,
            unitSuffix = " dp",
            onDismiss = { showBottomMarginDialog = false },
            onConfirm = { newValue ->
                viewModel.setNavBarBottomMarginDp(newValue)
                showBottomMarginDialog = false
            }
        )
    }

    if (showSizeDialog) {
        GlassNavBarSizeDialog(
            initialConfig = config,
            onDismiss = { showSizeDialog = false },
            onConfirm = { heightPct, maxWidthPct, spacingDp ->
                viewModel.setNavBarHeightPercent(heightPct)
                viewModel.setNavBarMaxWidthPercent(maxWidthPct)
                viewModel.setNavBarButtonSpacingDp(spacingDp)
                showSizeDialog = false
            }
        )
    }
}

@Composable
private fun NavBarToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = if (enabled) onCheckedChange else null,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colors.onPrimary,
                    checkedTrackColor = colors.primary,
                    uncheckedThumbColor = colors.textSecondary,
                    uncheckedTrackColor = colors.surfaceVariant
                )
            )
        }
    }
}

@Composable
private fun NavBarValueCard(
    title: String,
    subtitle: String,
    valueText: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = valueText,
                color = colors.primary,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun SingleSliderSettingDialog(
    title: String,
    initialValue: Int,
    defaultValue: Int,
    valueRange: IntRange,
    unitSuffix: String,
    previewConfigBuilder: ((Int) -> NavigationBarConfig)? = null,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    val colors = AppTheme.colors
    var draftValue by remember(initialValue) { mutableIntStateOf(initialValue) }

    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (previewConfigBuilder != null) {
                    val realScreenWidthDp = AppTheme.windowInfo.normalizedWidthDp.coerceAtLeast(240f)
                    val previewConfig = previewConfigBuilder(draftValue)
                    val previewHazeState = rememberHazeState()
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.secondaryBackground)
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val previewBoxWidthDp = maxWidth.value
                        val previewScale = (previewBoxWidthDp / realScreenWidthDp).coerceIn(0.42f, 1f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp)
                                .clipToBounds(),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .hazeSource(state = previewHazeState)
                                    .padding(horizontal = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(68.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(colors.primary.copy(alpha = 0.55f))
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(68.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f))
                                )
                            }
                            CompositionLocalProvider(LocalHazeState provides previewHazeState) {
                                BottomNavBar(
                                    navController = null,
                                    configOverride = previewConfig,
                                    isPreview = true,
                                    modifier = Modifier
                                        .requiredWidth(realScreenWidthDp.dp)
                                        .graphicsLayer {
                                            scaleX = previewScale
                                            scaleY = previewScale
                                        }
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "$draftValue$unitSuffix",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
                val stepSize = 5
                val sliderSteps = ((valueRange.last - valueRange.first) / stepSize - 1).coerceAtLeast(0)
                Slider(
                    value = draftValue.toFloat(),
                    onValueChange = { raw ->
                        val snapped = ((raw / stepSize).roundToInt() * stepSize)
                            .coerceIn(valueRange.first, valueRange.last)
                        draftValue = snapped
                    },
                    valueRange = valueRange.first.toFloat()..valueRange.last.toFloat(),
                    steps = sliderSteps,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.primary,
                        activeTrackColor = colors.primary,
                        inactiveTrackColor = colors.surfaceVariant
                    )
                )
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { draftValue = defaultValue }) {
                    Text("Reset")
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                TextButton(onClick = { onConfirm(draftValue) }) {
                    Text("OK")
                }
            }
        }
    )
}

@Composable
private fun GlassNavBarSizeDialog(
    initialConfig: NavigationBarConfig,
    onDismiss: () -> Unit,
    onConfirm: (heightPercent: Int, maxWidthPercent: Int, buttonSpacingDp: Int) -> Unit
) {
    val colors = AppTheme.colors
    var heightPercent by remember(initialConfig) { mutableIntStateOf(initialConfig.heightPercent) }
    var maxWidthPercent by remember(initialConfig) { mutableIntStateOf(initialConfig.maxWidthPercent) }
    var buttonSpacingDp by remember(initialConfig) { mutableIntStateOf(initialConfig.buttonSpacingDp) }

    val draftConfig = initialConfig.copy(
        bottomMarginDp = 0,
        heightPercent = heightPercent,
        maxWidthPercent = maxWidthPercent,
        buttonSpacingDp = buttonSpacingDp
    )

    AppAlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .padding(vertical = 16.dp),
        title = {
            Text(
                text = "Glass navigation bar size",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val realScreenWidthDp = AppTheme.windowInfo.normalizedWidthDp.coerceAtLeast(240f)
                val shownCount = calculateVisibleNavButtonCount(
                    availableWidthDp = realScreenWidthDp,
                    maxWidthPercent = maxWidthPercent,
                    buttonSpacingDp = buttonSpacingDp,
                    totalButtons = 3
                )
                val isCompactLandscape = AppTheme.windowInfo.isCompactLandscape
                val baseHeight = if (isCompactLandscape) 52.dp else 64.dp
                val scaledCapsuleHeight = baseHeight * (heightPercent.coerceIn(60, 150) / 100f)

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.secondaryBackground)
                        .padding(vertical = 16.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val previewBoxWidthDp = maxWidth.value
                    val previewScale = (previewBoxWidthDp / realScreenWidthDp).coerceIn(0.42f, 1f)
                    val previewAreaHeight = (scaledCapsuleHeight * previewScale + 28.dp).coerceAtLeast(88.dp)
                    val previewHazeState = rememberHazeState()

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(previewAreaHeight)
                                .clipToBounds(),
                            contentAlignment = Alignment.Center
                        ) {
                            // Two tinted background cards behind the preview bar to showcase glass translucency
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .hazeSource(state = previewHazeState)
                                    .padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(vertical = 8.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.primary.copy(alpha = 0.45f))
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(vertical = 8.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
                                )
                            }

                            CompositionLocalProvider(LocalHazeState provides previewHazeState) {
                                BottomNavBar(
                                    navController = null,
                                    configOverride = draftConfig,
                                    isPreview = true,
                                    modifier = Modifier
                                        .requiredWidth(realScreenWidthDp.dp)
                                        .graphicsLayer {
                                            scaleX = previewScale
                                            scaleY = previewScale
                                        }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Buttons shown: $shownCount of 3",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                LabeledSlider(
                    label = "Height",
                    valueText = "$heightPercent%",
                    value = heightPercent,
                    valueRange = 70..150,
                    onValueChange = { heightPercent = it }
                )

                LabeledSlider(
                    label = "Maximum width",
                    valueText = "$maxWidthPercent%",
                    value = maxWidthPercent,
                    valueRange = 40..100,
                    onValueChange = { maxWidthPercent = it }
                )

                LabeledSlider(
                    label = "Button spacing",
                    valueText = "$buttonSpacingDp dp",
                    value = buttonSpacingDp,
                    valueRange = 0..80,
                    onValueChange = { buttonSpacingDp = it }
                )
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {
                        heightPercent = NavigationBarConfig.DEFAULT_HEIGHT_PERCENT
                        maxWidthPercent = NavigationBarConfig.DEFAULT_MAX_WIDTH_PERCENT
                        buttonSpacingDp = NavigationBarConfig.DEFAULT_BUTTON_SPACING_DP
                    }
                ) {
                    Text("Reset")
                }
                Spacer(modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
                TextButton(onClick = { onConfirm(heightPercent, maxWidthPercent, buttonSpacingDp) }) {
                    Text("OK")
                }
            }
        }
    )
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Int,
    valueRange: IntRange,
    onValueChange: (Int) -> Unit
) {
    val colors = AppTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colors.textPrimary
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary
            )
        }
        val stepSize = 5
        val sliderSteps = ((valueRange.last - valueRange.first) / stepSize - 1).coerceAtLeast(0)
        Slider(
            value = value.toFloat(),
            onValueChange = { raw ->
                val snapped = ((raw / stepSize).roundToInt() * stepSize)
                    .coerceIn(valueRange.first, valueRange.last)
                onValueChange(snapped)
            },
            valueRange = valueRange.first.toFloat()..valueRange.last.toFloat(),
            steps = sliderSteps,
            colors = SliderDefaults.colors(
                thumbColor = colors.primary,
                activeTrackColor = colors.primary,
                inactiveTrackColor = colors.surfaceVariant
            )
        )
    }
}
