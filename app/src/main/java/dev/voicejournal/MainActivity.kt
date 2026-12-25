package dev.voicejournal

import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.data.local.datastore.SecurityRecoveryReason
import androidx.compose.runtime.rememberCoroutineScope
import dev.voicejournal.domain.model.AppLockMode
import dev.voicejournal.domain.model.AppLockTimeout
import dev.voicejournal.domain.model.LocalNavigationBarConfig
import dev.voicejournal.domain.model.NavigationBarConfig
import dev.voicejournal.ui.theme.AppThemeMode
import dev.voicejournal.ui.navigation.AppNavHost
import dev.voicejournal.ui.designsystem.components.buttons.AppPrimaryButton
import dev.voicejournal.ui.designsystem.components.dialogs.AppAlertDialog
import dev.voicejournal.ui.designsystem.theme.AppTheme
import dev.voicejournal.ui.designsystem.theme.VoiceTheme
import dev.voicejournal.ui.designsystem.theme.tabularNumbers
import dev.voicejournal.ui.designsystem.tokens.IconSize
import dev.voicejournal.ui.designsystem.tokens.Spacing
import dev.voicejournal.audio.AudioPlayerManager
import javax.inject.Inject

import android.content.Intent

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var userPreferencesManager: UserPreferencesManager

    @Inject
    lateinit var audioPlayerManager: AudioPlayerManager

    private var lastStopTimestamp: Long = 0L
    private var openEntryIdState = mutableLongStateOf(-1L)
    private var openNewNoteState = mutableStateOf(false)
    private var lastActiveEntryIdBeforeLock: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lastStopTimestamp = savedInstanceState?.getLong("last_stop_timestamp", 0L) ?: 0L
        lastActiveEntryIdBeforeLock = savedInstanceState?.getLong("last_active_entry_id", -1L) ?: -1L
        handleIntent(intent)
        enableEdgeToEdge()
        setContent {
            val appThemeMode by userPreferencesManager.appThemeMode.collectAsState(initial = AppThemeMode.SYSTEM)
            val systemLightTheme by userPreferencesManager.systemLightTheme.collectAsState(initial = AppThemeMode.LIGHT_PREMIUM)
            val systemDarkTheme by userPreferencesManager.systemDarkTheme.collectAsState(initial = AppThemeMode.DARK)
            val isScreenPrivacyEnabled by userPreferencesManager.isScreenPrivacyEnabled.collectAsState(initial = false)
            val appLockConfig by userPreferencesManager.appLockConfig.collectAsState(initial = null)
            val securityRecoveryReason by userPreferencesManager.securityRecoveryReason.collectAsState(initial = SecurityRecoveryReason.NONE)
            val navBarConfig by userPreferencesManager.navigationBarConfig.collectAsState(initial = NavigationBarConfig())
            val scope = rememberCoroutineScope()

            val currentConfig = appLockConfig
            val appLockMode = currentConfig?.appLockMode
            var isAppUnlocked by rememberSaveable { mutableStateOf(false) }
            var isInitialCheckDone by rememberSaveable { mutableStateOf(false) }
            var biometricErrorMessage by remember { mutableStateOf<String?>(null) }
            val lifecycleOwner = LocalLifecycleOwner.current
            val latestConfig by rememberUpdatedState(currentConfig)

            LaunchedEffect(isScreenPrivacyEnabled) {
                if (isScreenPrivacyEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(appLockMode) {
                val currentMode = appLockMode ?: return@LaunchedEffect
                if (!isInitialCheckDone) {
                    isInitialCheckDone = true
                    isAppUnlocked = (currentMode == AppLockMode.NONE)
                } else if (currentMode == AppLockMode.NONE) {
                    isAppUnlocked = true
                    biometricErrorMessage = null
                }
            }

            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_STOP) {
                        if (!isChangingConfigurations) {
                            lastStopTimestamp = android.os.SystemClock.elapsedRealtime()
                        }
                    } else if (event == Lifecycle.Event.ON_START) {
                        val config = latestConfig
                        val currentMode = config?.appLockMode ?: AppLockMode.NONE
                        val timeout = config?.appLockTimeout ?: AppLockTimeout.IMMEDIATELY
                        val wasPicker = dev.voicejournal.ui.util.AppLockStateManager.consumeTransientPicker()
                        if (currentMode != AppLockMode.NONE && lastStopTimestamp > 0L) {
                            val elapsed = android.os.SystemClock.elapsedRealtime() - lastStopTimestamp
                            if (!wasPicker && elapsed >= timeout.timeoutMillis) {
                                if (lastActiveEntryIdBeforeLock > 0L && openEntryIdState.longValue == -1L) {
                                    openEntryIdState.longValue = lastActiveEntryIdBeforeLock
                                }
                                isAppUnlocked = false
                                biometricErrorMessage = null
                            }
                            lastStopTimestamp = 0L
                        }
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            VoiceTheme(
                themeMode = appThemeMode,
                preferredLightMode = systemLightTheme,
                preferredDarkMode = systemDarkTheme
            ) {
                CompositionLocalProvider(LocalNavigationBarConfig provides navBarConfig) {
                if (securityRecoveryReason != SecurityRecoveryReason.NONE) {
                    AppAlertDialog(
                        onDismissRequest = {
                            scope.launch { userPreferencesManager.clearSecurityRecoveryReason() }
                        },
                        title = {
                            Text(
                                text = "Security Reset",
                                style = MaterialTheme.typography.titleMedium
                            )
                        },
                        text = {
                            val message = when (securityRecoveryReason) {
                                SecurityRecoveryReason.KEYSTORE_INVALIDATED -> "Your device's biometric or secure lock screen settings changed. For your protection, your app lock has been reset."
                                SecurityRecoveryReason.RESTORE_INCONSISTENT_SECURITY_STATE -> "The restored backup contained an invalid security configuration. App Lock has been reset to protect your data."
                                else -> "A security error occurred and your app lock has been reset."
                            }
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                scope.launch { userPreferencesManager.clearSecurityRecoveryReason() }
                            }) {
                                Text("Got it", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    )
                }

                val colors = AppTheme.colors

                if (currentConfig == null) {
                    // Awaiting security & lock preferences on initial cold frame:
                    // Render a clean background surface to prevent layout jumping or premature route mounting
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = colors.background
                    ) {}
                } else if (currentConfig.appLockMode != AppLockMode.NONE && !isAppUnlocked) {
                    // Lock Screen Overlay
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = colors.background
                    ) {
                        if (currentConfig.appLockMode == AppLockMode.BIOMETRIC) {
                            BiometricLockScreen(
                                errorMessage = biometricErrorMessage,
                                onAuthenticateClick = {
                                    biometricErrorMessage = null
                                    triggerBiometricAuth(
                                        onUnlocked = {
                                            biometricErrorMessage = null
                                            isAppUnlocked = true
                                        },
                                        onError = { message -> biometricErrorMessage = message }
                                    )
                                },
                                onAutoAuthNeeded = {
                                    triggerBiometricAuth(
                                        onUnlocked = {
                                            biometricErrorMessage = null
                                            isAppUnlocked = true
                                        },
                                        onError = { message -> biometricErrorMessage = message }
                                    )
                                }
                            )
                        } else if (currentConfig.appLockMode == AppLockMode.CUSTOM_PIN) {
                            val correctPin = currentConfig.customPin
                            if (!correctPin.isNullOrBlank()) {
                                CustomPinLockScreen(
                                    correctPin = correctPin,
                                    failedAttempts = currentConfig.pinFailedAttempts,
                                    lockoutEndTime = currentConfig.pinLockoutEndTime,
                                    onUnlocked = { _ ->
                                        lifecycleScope.launch {
                                            userPreferencesManager.clearFailedPinAttempts()
                                        }
                                        isAppUnlocked = true
                                    },
                                    onFailedAttempt = {
                                        lifecycleScope.launch {
                                            userPreferencesManager.registerFailedPinAttempt()
                                        }
                                    }
                                )
                            }
                        }
                    }
                } else {
                    val navController = rememberNavController()
                    LaunchedEffect(navController) {
                        navController.currentBackStackEntryFlow.collect { backStackEntry ->
                            val route = backStackEntry.destination.route
                            lastActiveEntryIdBeforeLock = if (route?.startsWith("NoteDetail") == true) {
                                backStackEntry.arguments?.getLong("entryId") ?: -1L
                            } else {
                                -1L
                            }
                        }
                    }
                    val targetEntryId = openEntryIdState.longValue
                    val shouldOpenNewNote = openNewNoteState.value
                    AppNavHost(
                        navController = navController,
                        openEntryId = targetEntryId,
                        openNewNote = shouldOpenNewNote,
                        onEntryNavigated = {
                            openEntryIdState.longValue = -1L
                            openNewNoteState.value = false
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong("last_stop_timestamp", lastStopTimestamp)
        outState.putLong("last_active_entry_id", lastActiveEntryIdBeforeLock)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra("open_new_note", false)) {
            openNewNoteState.value = true
            return
        }
        val isFromNotification = intent.getBooleanExtra("from_notification", false) ||
                intent.action == "dev.voicejournal.action.NOTIFICATION_CLICK" ||
                intent.action?.startsWith("dev.voicejournal.action.OPEN_NOTE_") == true

        val idFromExtra = intent.getLongExtra("open_entry_id", -1L)
        val activePlayerEntryId = (audioPlayerManager.playbackState.value as? dev.voicejournal.audio.PlayerState.Playing)?.entryId
            ?: (audioPlayerManager.playbackState.value as? dev.voicejournal.audio.PlayerState.Paused)?.entryId
            ?: audioPlayerManager.currentEntryId
            ?: -1L

        val targetId = if (idFromExtra != -1L) idFromExtra else activePlayerEntryId

        if (isFromNotification && targetId != -1L) {
            openEntryIdState.longValue = targetId
        } else if (idFromExtra != -1L) {
            openEntryIdState.longValue = idFromExtra
        }
    }

    private fun triggerBiometricAuth(
        onUnlocked: () -> Unit,
        onError: (String?) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onError(null)
                onUnlocked()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                Log.w("BiometricAuth", "Biometric authentication error: code=$errorCode")
                val isUserCancel = errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                    errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                    errorCode == BiometricPrompt.ERROR_CANCELED
                if (!isUserCancel) {
                    onError(errString.toString().ifBlank { "Biometric authentication unavailable. Please try again." })
                }
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                Log.w("BiometricAuth", "Biometric authentication failed: credential not recognized")
                onError("Authentication not recognized. Please try again.")
            }
        })

        val authenticators = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Voice Journal")
            .setSubtitle("Use your biometric or device credential to access your journal")
            .setAllowedAuthenticators(authenticators)
            .build()

        try {
            biometricPrompt.authenticate(promptInfo)
        } catch (e: Exception) {
            Log.e("BiometricAuth", "Failed to launch biometric prompt", e)
            onError("Unable to start biometric authentication.")
        }
    }
}

@Composable
fun BiometricLockScreen(
    errorMessage: String? = null,
    onAuthenticateClick: () -> Unit,
    onAutoAuthNeeded: () -> Unit
) {
    val colors = AppTheme.colors
    LaunchedEffect(Unit) {
        onAutoAuthNeeded()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.SpaceXl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = "Locked",
            tint = colors.primary,
            modifier = Modifier.size(IconSize.IconHero)
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceXl))

        Text(
            text = "Voice Journal Locked",
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceXs))

        Text(
            text = errorMessage ?: "Authenticate to access your private journal notes.",
            style = MaterialTheme.typography.bodyMedium,
            color = if (errorMessage != null) colors.error else colors.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(Spacing.Space2Xl))

        AppPrimaryButton(
            onClick = onAuthenticateClick,
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .widthIn(max = 320.dp)
        ) {
            Text(
                text = "Unlock with Biometrics",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun CustomPinLockScreen(
    correctPin: String,
    failedAttempts: Int,
    lockoutEndTime: Long,
    onUnlocked: (String) -> Unit,
    onFailedAttempt: () -> Unit
) {
    val colors = AppTheme.colors
    val windowInfo = AppTheme.windowInfo
    val keySize = if (windowInfo.isCompactHeight || windowInfo.isCompactLandscape) 54.dp else 64.dp
    // Support existing legacy 4-digit PINs seamlessly alongside new 6-digit PINs so upgraders are never locked out.
    val requiredPinLength = correctPin.length.coerceAtLeast(4)
    val maxAttempts = UserPreferencesManager.MAX_PIN_FAILED_ATTEMPTS
    // Use remember (not rememberSaveable) so plaintext PIN digits are never serialized into saved instance state.
    var enteredPin by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    var remainingLockout by remember(lockoutEndTime) {
        mutableStateOf((lockoutEndTime - System.currentTimeMillis()).coerceAtLeast(0L))
    }

    LaunchedEffect(lockoutEndTime) {
        while (lockoutEndTime > System.currentTimeMillis()) {
            remainingLockout = lockoutEndTime - System.currentTimeMillis()
            kotlinx.coroutines.delay(500)
        }
        remainingLockout = 0L
    }

    val isLockedOut = remainingLockout > 0
    val lockoutSeconds = ((remainingLockout + 999L) / 1000L).coerceAtLeast(1L)
    val lockoutFormatted = when {
        lockoutSeconds >= 3600L -> {
            val h = lockoutSeconds / 3600L
            val m = (lockoutSeconds % 3600L) / 60L
            "${h}h ${m}m"
        }
        lockoutSeconds >= 60L -> {
            val m = lockoutSeconds / 60L
            val s = lockoutSeconds % 60L
            if (s == 0L) "${m}m" else "${m}m ${s}s"
        }
        else -> "${lockoutSeconds}s"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.SpaceXl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = "Locked",
            tint = if (isError) colors.error else colors.primary,
            modifier = Modifier.size(IconSize.IconHero)
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceXl))

        Text(
            text = "Enter Custom PIN",
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceXs))

        val inProgressiveLockout = failedAttempts >= maxAttempts
        val attemptsLeft = (maxAttempts - failedAttempts).coerceAtLeast(0)
        val attemptsLabel = if (attemptsLeft == 1) "1 attempt left." else "$attemptsLeft attempts left."
        Text(
            text = when {
                isLockedOut -> "Too many attempts. Try again in $lockoutFormatted"
                isError && inProgressiveLockout -> "Incorrect PIN. Locked again."
                isError && attemptsLeft > 0 -> "Incorrect PIN. $attemptsLabel"
                inProgressiveLockout -> "Enter your $requiredPinLength-digit PIN (next wrong try locks immediately)"
                failedAttempts > 0 -> attemptsLabel
                else -> "Enter your $requiredPinLength-digit security PIN"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError || isLockedOut) colors.error else colors.textSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(Spacing.SpaceXl))

        // PIN Indicator Dots
        val dotSize = if (requiredPinLength > 4) 16.dp else Spacing.SpaceLg
        val dotSpacing = if (requiredPinLength > 4) Spacing.SpaceMd else Spacing.SpaceLg
        Row(
            horizontalArrangement = Arrangement.spacedBy(dotSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0 until requiredPinLength) {
                val filled = i < enteredPin.length
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .background(
                            color = if (filled) (if (isError) colors.error else colors.primary) else colors.surfaceVariant,
                            shape = CircleShape
                        )
                )
            }
        }

        Spacer(modifier = Modifier.height(Spacing.Space2Xl))

        // Custom Numeric Keypad
        val keys = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "⌫")
        )

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.SpaceMd)) {
            keys.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.SpaceLg)) {
                    row.forEach { key ->
                        if (key.isEmpty()) {
                            Spacer(modifier = Modifier.size(keySize))
                        } else {
                            Surface(
                                onClick = {
                                    if (isLockedOut) return@Surface

                                    if (key == "⌫") {
                                        if (enteredPin.isNotEmpty()) {
                                            enteredPin = enteredPin.dropLast(1)
                                            isError = false
                                        }
                                    } else if (enteredPin.length < requiredPinLength) {
                                        enteredPin += key
                                        isError = false
                                        if (enteredPin.length == requiredPinLength) {
                                            val matched = java.security.MessageDigest.isEqual(
                                                enteredPin.toByteArray(Charsets.UTF_8),
                                                correctPin.toByteArray(Charsets.UTF_8)
                                            )
                                            if (matched) {
                                                onUnlocked(enteredPin)
                                            } else {
                                                isError = true
                                                enteredPin = ""
                                                onFailedAttempt()
                                            }
                                        }
                                    }
                                },
                                shape = CircleShape,
                                color = colors.surface,
                                modifier = Modifier.size(keySize)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = key,
                                        style = MaterialTheme.typography.titleLarge.tabularNumbers(),
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
