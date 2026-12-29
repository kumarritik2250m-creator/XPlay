@file:OptIn(ExperimentalMaterial3Api::class)

package com.xplay.media.ui.vault

import android.content.Context
import android.content.ContextWrapper
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xplay.media.data.db.VaultItemEntity
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.MediaFormatters
import com.xplay.media.data.model.MediaKind
import com.xplay.media.data.model.VideoItem
import com.xplay.media.ui.components.FastScrollerLabels
import com.xplay.media.ui.components.XPlayFastScroller
import com.xplay.media.ui.components.XPlayWordmark
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.theme.MatteHairline
import com.xplay.media.ui.theme.MatteSurface
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.SurfaceGlassSheet
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class VaultUnlockMode {
    LOCKED,
    REAL,
    DECOY,
}

private const val VAULT_BIOMETRIC_AUTHENTICATORS =
    BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK

private fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return null
}

private fun checkBiometricStatus(context: Context): Pair<Boolean, String?> {
    val manager = BiometricManager.from(context)
    return when (manager.canAuthenticate(VAULT_BIOMETRIC_AUTHENTICATORS)) {
        BiometricManager.BIOMETRIC_SUCCESS -> true to null
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE ->
            false to "Biometric hardware is unavailable on this device."
        BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE ->
            false to "Biometric sensor is currently unavailable."
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
            false to "No fingerprint or biometric enrolled in device settings."
        else ->
            false to "Biometric unlock is not available on this device."
    }
}

private fun launchVaultBiometricPrompt(
    activity: FragmentActivity,
    onAuthenticated: () -> Unit,
) {
    val executor = ContextCompat.getMainExecutor(activity)
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            onAuthenticated()
        }
    }
    val prompt = BiometricPrompt(activity, executor, callback)
    val promptInfo = BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock Private Vault")
        .setSubtitle("Verify your fingerprint to open encrypted media")
        .setNegativeButtonText("Use PIN")
        .setAllowedAuthenticators(VAULT_BIOMETRIC_AUTHENTICATORS)
        .build()
    runCatching { prompt.authenticate(promptInfo) }
}

/**
 * Real PIN-locked encrypted Private Vault screen (Matte OLED Dark aesthetic).
 * Uses Android Keystore AES-256-GCM encryption via VaultManager, PBKDF2-HMAC-SHA256 PIN hashing,
 * optional BiometricPrompt fingerprint unlock, and silent Decoy PIN support.
 */
@Composable
fun VaultScreen(
    isPinConfigured: Boolean,
    unlockMode: VaultUnlockMode,
    isTabActive: Boolean,
    isBusy: Boolean,
    vaultItems: List<VaultItemEntity>,
    availableVideos: List<VideoItem>,
    availableAudio: List<AudioItem>,
    vaultBiometricEnabled: Boolean,
    isDecoyPinConfigured: Boolean,
    onSetPin: (String) -> Unit,
    onVerifyPin: (String) -> Boolean,
    onVerifyDecoyPin: (String) -> Boolean,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onSetDecoyPin: (String) -> Unit,
    onRemoveDecoyPin: () -> Unit,
    onUnlocked: () -> Unit,
    onDecoyUnlocked: () -> Unit,
    onLockNow: () -> Unit,
    onLockVideo: (VideoItem) -> Unit,
    onLockAudio: (AudioItem) -> Unit,
    onPlayVaultItem: (VaultItemEntity) -> Unit,
    onRestoreVaultItem: (VaultItemEntity) -> Unit,
    onDeleteVaultItem: (VaultItemEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val canvas = XPlayThemeValues.tokens.canvas
    val accent = XPlayThemeValues.tokens.accent
    val isDecoy = unlockMode == VaultUnlockMode.DECOY
    val displayedItems = if (isDecoy) emptyList() else vaultItems
    var showAddPicker by remember { mutableStateOf(false) }
    var showSecuritySheet by remember { mutableStateOf(false) }
    var showDecoyPinSheet by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<VaultItemEntity?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvas)
            .statusBarsPadding(),
    ) {
        when {
            !isPinConfigured -> {
                VaultPinSetupView(
                    onPinConfirmed = onSetPin,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            unlockMode == VaultUnlockMode.LOCKED -> {
                VaultPinLockView(
                    isTabActive = isTabActive,
                    vaultBiometricEnabled = vaultBiometricEnabled,
                    isDecoyPinConfigured = isDecoyPinConfigured,
                    onVerifyPin = onVerifyPin,
                    onVerifyDecoyPin = onVerifyDecoyPin,
                    onSuccess = onUnlocked,
                    onDecoySuccess = onDecoyUnlocked,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            XPlayWordmark()
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Private Vault · ${displayedItems.size} ${if (displayedItems.size == 1) "file" else "files"}",
                                color = TextMuted,
                                fontSize = 12.5.sp,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (!isDecoy) {
                                IconButton(
                                    onClick = { showSecuritySheet = true },
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(MatteSurface)
                                        .border(1.dp, MatteHairline, CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Settings,
                                        contentDescription = "Vault security settings",
                                        tint = PrimaryWhite,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { showAddPicker = true },
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(MatteSurface)
                                        .border(1.dp, MatteHairline, CircleShape),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Add,
                                        contentDescription = "Add media to Vault",
                                        tint = PrimaryWhite,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = onLockNow,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MatteSurface)
                                    .border(1.dp, MatteHairline, CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = "Lock Vault now",
                                    tint = accent,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }

                    HorizontalDivider(thickness = 1.dp, color = MatteHairline)

                    if (!isDecoy && isBusy) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MatteSurface)
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(
                                color = accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Encrypting or decrypting local file securely...",
                                color = TextSecondary,
                                fontSize = 12.5.sp,
                            )
                        }
                    }

                    if (displayedItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(MatteSurface)
                                        .border(1.dp, MatteHairline, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LockOpen,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                                Text(
                                    text = "Your Vault is empty",
                                    color = PrimaryWhite,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Files moved here are encrypted with AES-256-GCM inside app-private storage, invisible to Gallery and other apps.",
                                    color = TextMuted,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 19.sp,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                if (!isDecoy) {
                                    Button(
                                        onClick = { showAddPicker = true },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = PrimaryWhite,
                                            contentColor = OnPrimaryBlack,
                                        ),
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Add Media",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                        )
                                    }
                                } else {
                                    Button(
                                        onClick = onLockNow,
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = PrimaryWhite,
                                            contentColor = OnPrimaryBlack,
                                        ),
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Lock Vault",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val vaultListState = rememberLazyListState()
                        XPlayFastScroller(
                            state = vaultListState,
                            modifier = Modifier.fillMaxSize(),
                            labelProvider = { idx ->
                                displayedItems.getOrNull(idx)?.let {
                                    FastScrollerLabels.formatMonthYearMs(it.lockedAtMs)
                                        ?: FastScrollerLabels.firstLetter(it.originalDisplayName)
                                }
                            },
                        ) {
                            LazyColumn(
                                state = vaultListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(
                                    items = displayedItems,
                                    key = { it.id },
                                    contentType = { if (it.mediaType == "VIDEO") "vault_video" else "vault_audio" },
                                ) { item ->
                                    VaultItemCard(
                                        item = item,
                                        onPlay = { onPlayVaultItem(item) },
                                        onRestore = { onRestoreVaultItem(item) },
                                        onDelete = { deleteCandidate = item },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (!isDecoy && showAddPicker) {
        VaultAddMediaSheet(
            videos = availableVideos,
            audioTracks = availableAudio,
            onDismiss = { showAddPicker = false },
            onPickVideo = {
                showAddPicker = false
                onLockVideo(it)
            },
            onPickAudio = {
                showAddPicker = false
                onLockAudio(it)
            },
        )
    }

    if (!isDecoy && showSecuritySheet) {
        VaultSecuritySheet(
            biometricEnabled = vaultBiometricEnabled,
            isDecoyPinConfigured = isDecoyPinConfigured,
            onToggleBiometric = onSetBiometricEnabled,
            onOpenDecoyPinSetup = {
                showSecuritySheet = false
                showDecoyPinSheet = true
            },
            onRemoveDecoyPin = onRemoveDecoyPin,
            onDismiss = { showSecuritySheet = false },
        )
    }

    if (!isDecoy && showDecoyPinSheet) {
        VaultDecoyPinSetupSheet(
            isReplacing = isDecoyPinConfigured,
            onMatchesRealPin = onVerifyPin,
            onConfirmDecoyPin = { pin ->
                showDecoyPinSheet = false
                onSetDecoyPin(pin)
            },
            onDismiss = { showDecoyPinSheet = false },
        )
    }

    if (!isDecoy) {
        deleteCandidate?.let { target ->
            AlertDialog(
                onDismissRequest = { deleteCandidate = null },
                containerColor = MatteSurface,
                titleContentColor = PrimaryWhite,
                textContentColor = TextSecondary,
                title = { Text("Delete permanently?", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        "\"${target.originalDisplayName}\" will be permanently erased from your encrypted Vault. This cannot be undone.",
                        fontSize = 13.5.sp,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            deleteCandidate = null
                            onDeleteVaultItem(target)
                        },
                    ) {
                        Text("Delete", color = accent, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deleteCandidate = null }) {
                        Text("Cancel", color = TextSecondary)
                    }
                },
            )
        }
    }
}

@Composable
private fun VaultItemCard(
    item: VaultItemEntity,
    onPlay: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val isVideo = item.mediaType == MediaKind.VIDEO.name
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(14.dp))
            .background(MatteSurface)
            .border(1.dp, MatteHairline, RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onPlay,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1E1E24)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isVideo) Icons.Outlined.Videocam else Icons.Outlined.MusicNote,
                contentDescription = null,
                tint = PrimaryWhite,
                modifier = Modifier.size(21.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.originalDisplayName,
                color = PrimaryWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${if (isVideo) "Video" else "Audio"} · ${MediaFormatters.formatBytes(item.sizeBytes)} · ${MediaFormatters.formatTimestamp(item.durationMs)}",
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
        IconButton(onClick = onPlay, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = Icons.Outlined.PlayCircleOutline,
                contentDescription = "Play",
                tint = PrimaryWhite,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = onRestore, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = Icons.Outlined.RestoreFromTrash,
                contentDescription = "Restore to gallery",
                tint = TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Delete permanently",
                tint = XPlayThemeValues.tokens.accent,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun VaultPinSetupView(
    onPinConfirmed: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var firstPin by remember { mutableStateOf("") }
    var entered by remember { mutableStateOf("") }
    var confirming by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    VaultPinKeypadScaffold(
        title = if (confirming) "Confirm your PIN" else "Create Vault PIN",
        subtitle = if (confirming) {
            "Re-enter your 4-digit PIN to lock Private Vault"
        } else {
            "Choose a 4-digit PIN to encrypt private videos and audio"
        },
        enteredCount = entered.length,
        errorText = errorText,
        shakeOffsetX = 0f,
        onDigit = { digit ->
            if (entered.length < 4) {
                errorText = null
                val next = entered + digit
                entered = next
                if (next.length == 4) {
                    if (!confirming) {
                        firstPin = next
                        entered = ""
                        confirming = true
                    } else if (next == firstPin) {
                        onPinConfirmed(next)
                    } else {
                        errorText = "PINs did not match. Try again."
                        entered = ""
                        firstPin = ""
                        confirming = false
                    }
                }
            }
        },
        onBackspace = {
            if (entered.isNotEmpty()) {
                entered = entered.dropLast(1)
                errorText = null
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun VaultPinLockView(
    isTabActive: Boolean,
    vaultBiometricEnabled: Boolean,
    isDecoyPinConfigured: Boolean,
    onVerifyPin: (String) -> Boolean,
    onVerifyDecoyPin: (String) -> Boolean,
    onSuccess: () -> Unit,
    onDecoySuccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() }
    val (biometricAvailable, _) = remember(context, isTabActive, vaultBiometricEnabled) {
        checkBiometricStatus(context)
    }
    val canUseBiometric = vaultBiometricEnabled && biometricAvailable && activity != null
    var autoTriggeredThisLock by remember { mutableStateOf(false) }

    LaunchedEffect(isTabActive, canUseBiometric) {
        if (!isTabActive) {
            autoTriggeredThisLock = false
        } else if (canUseBiometric && !autoTriggeredThisLock) {
            autoTriggeredThisLock = true
            activity?.let { act -> launchVaultBiometricPrompt(act, onSuccess) }
        }
    }

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val accent = XPlayThemeValues.tokens.accent
    var entered by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }
    val shakeAnim = remember { Animatable(0f) }

    VaultPinKeypadScaffold(
        title = "Private Vault",
        subtitle = "Enter your 4-digit PIN to unlock encrypted media",
        enteredCount = entered.length,
        errorText = errorText,
        shakeOffsetX = shakeAnim.value,
        onDigit = { digit ->
            if (entered.length < 4) {
                errorText = null
                val next = entered + digit
                entered = next
                if (next.length == 4) {
                    when {
                        onVerifyPin(next) -> {
                            entered = ""
                            onSuccess()
                        }
                        isDecoyPinConfigured && onVerifyDecoyPin(next) -> {
                            entered = ""
                            onDecoySuccess()
                        }
                        else -> {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            errorText = "Incorrect PIN"
                            entered = ""
                            scope.launch {
                                listOf(-18f, 18f, -12f, 12f, -6f, 0f).forEach { target ->
                                    shakeAnim.animateTo(target, tween(45))
                                }
                            }
                        }
                    }
                }
            }
        },
        onBackspace = {
            if (entered.isNotEmpty()) {
                entered = entered.dropLast(1)
                errorText = null
            }
        },
        bottomLeftContent = if (canUseBiometric) {
            {
                val interaction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .pressScale(interaction, pressedScale = 0.92f)
                        .clip(CircleShape)
                        .background(MatteSurface)
                        .border(1.dp, MatteHairline, CircleShape)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = {
                                activity?.let { act -> launchVaultBiometricPrompt(act, onSuccess) }
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = "Unlock with fingerprint",
                        tint = accent,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        } else {
            null
        },
        modifier = modifier,
    )
}

@Composable
fun VaultPinKeypadScaffold(
    title: String,
    subtitle: String,
    enteredCount: Int,
    errorText: String?,
    shakeOffsetX: Float,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    bottomLeftContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val accent = XPlayThemeValues.tokens.accent
    val rows = remember {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("BIO", "0", "DEL"),
        )
    }

    Column(
        modifier = modifier
            .padding(horizontal = 32.dp)
            .padding(bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MatteSurface)
                .border(1.dp, MatteHairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(25.dp),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            color = PrimaryWhite,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            color = TextMuted,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(24.dp))

        // PIN Dots
        Row(
            modifier = Modifier.offset { IntOffset(shakeOffsetX.roundToInt(), 0) },
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(4) { idx ->
                val filled = idx < enteredCount
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(if (filled) accent else Color.Transparent)
                        .border(1.5.dp, if (filled) accent else TextMuted, CircleShape),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = errorText ?: " ",
            color = accent,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(modifier = Modifier.height(22.dp))

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            rows.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    row.forEach { key ->
                        when (key) {
                            "BIO" -> {
                                if (bottomLeftContent != null) {
                                    bottomLeftContent()
                                } else {
                                    Spacer(modifier = Modifier.size(68.dp))
                                }
                            }
                            "DEL" -> {
                                val interaction = remember { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .pressScale(interaction, pressedScale = 0.92f)
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                            onClick = onBackspace,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Backspace,
                                        contentDescription = "Backspace",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            else -> {
                                val interaction = remember { MutableInteractionSource() }
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .pressScale(interaction, pressedScale = 0.92f)
                                        .clip(CircleShape)
                                        .background(MatteSurface)
                                        .border(1.dp, MatteHairline, CircleShape)
                                        .clickable(
                                            interactionSource = interaction,
                                            indication = null,
                                            onClick = { onDigit(key) },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = key,
                                        color = PrimaryWhite,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.SemiBold,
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

@Composable
private fun VaultAddMediaSheet(
    videos: List<VideoItem>,
    audioTracks: List<AudioItem>,
    onDismiss: () -> Unit,
    onPickVideo: (VideoItem) -> Unit,
    onPickAudio: (AudioItem) -> Unit,
) {
    var showVideos by remember { mutableStateOf(true) }
    val accent = XPlayThemeValues.tokens.accent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceGlassSheet,
        contentColor = PrimaryWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Lock Media in Vault",
                color = PrimaryWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(true to "Videos (${videos.size})", false to "Audio (${audioTracks.size})").forEach { (isVid, label) ->
                    val selected = showVideos == isVid
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) PrimaryWhite else MatteSurface)
                            .border(1.dp, if (selected) PrimaryWhite else MatteHairline, CircleShape)
                            .clickable { showVideos = isVid }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = label,
                            color = if (selected) OnPrimaryBlack else TextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            HorizontalDivider(color = MatteHairline)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (showVideos) {
                    if (videos.isEmpty()) {
                        item {
                            Text("No local videos found.", color = TextMuted, fontSize = 13.sp)
                        }
                    } else {
                        items(videos, key = { it.mediaKey }) { video ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MatteSurface)
                                    .clickable { onPickVideo(video) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Outlined.Videocam, null, tint = accent, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(video.title, color = PrimaryWhite, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${video.bucketName} · ${video.formattedSize}", color = TextMuted, fontSize = 11.5.sp)
                                }
                                Icon(Icons.Outlined.Lock, null, tint = TextSecondary, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                } else {
                    if (audioTracks.isEmpty()) {
                        item {
                            Text("No local audio tracks found.", color = TextMuted, fontSize = 13.sp)
                        }
                    } else {
                        items(audioTracks, key = { it.mediaKey }) { track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MatteSurface)
                                    .clickable { onPickAudio(track) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Outlined.MusicNote, null, tint = accent, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(track.title, color = PrimaryWhite, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${track.artist} · ${track.formattedSize}", color = TextMuted, fontSize = 11.5.sp)
                                }
                                Icon(Icons.Outlined.Lock, null, tint = TextSecondary, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultSecuritySheet(
    biometricEnabled: Boolean,
    isDecoyPinConfigured: Boolean,
    onToggleBiometric: (Boolean) -> Unit,
    onOpenDecoyPinSetup: () -> Unit,
    onRemoveDecoyPin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val accent = XPlayThemeValues.tokens.accent
    val (biometricAvailable, unavailableReason) = remember(context) {
        checkBiometricStatus(context)
    }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MatteSurface,
        contentColor = PrimaryWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Vault Security",
                color = PrimaryWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )

            // 1. Fingerprint / Biometric Unlock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF09090B))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Fingerprint,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Fingerprint Unlock",
                        color = PrimaryWhite,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (biometricAvailable) {
                            "Use biometric prompt to unlock Vault"
                        } else {
                            unavailableReason ?: "Biometric unlock unavailable"
                        },
                        color = TextMuted,
                        fontSize = 12.sp,
                    )
                }
                Switch(
                    checked = biometricEnabled && biometricAvailable,
                    onCheckedChange = { enable ->
                        if (enable && !biometricAvailable) {
                            statusNotice = unavailableReason ?: "Biometric unlock is unavailable."
                            onToggleBiometric(false)
                        } else {
                            statusNotice = null
                            onToggleBiometric(enable)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = PrimaryWhite,
                        checkedTrackColor = accent,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = Color(0xFF232329),
                        uncheckedBorderColor = Color.Transparent,
                    ),
                )
            }

            if (statusNotice != null) {
                Text(
                    text = statusNotice.orEmpty(),
                    color = accent,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            // 2. Decoy PIN
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF09090B))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(21.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Decoy PIN",
                            color = PrimaryWhite,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (isDecoyPinConfigured) {
                                "Configured · opens an empty Vault view"
                            } else {
                                "Set a secondary PIN that opens an empty Vault"
                            },
                            color = TextMuted,
                            fontSize = 12.sp,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onOpenDecoyPinSetup,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryWhite,
                            contentColor = OnPrimaryBlack,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                    ) {
                        Text(
                            text = if (isDecoyPinConfigured) "Change PIN" else "Set Decoy PIN",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    if (isDecoyPinConfigured) {
                        Button(
                            onClick = onRemoveDecoyPin,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF232329),
                                contentColor = PrimaryWhite,
                            ),
                            modifier = Modifier.height(42.dp),
                        ) {
                            Text(
                                text = "Remove",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultDecoyPinSetupSheet(
    isReplacing: Boolean,
    onMatchesRealPin: (String) -> Boolean,
    onConfirmDecoyPin: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var firstPin by remember { mutableStateOf("") }
    var entered by remember { mutableStateOf("") }
    var confirming by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF09090B),
        contentColor = PrimaryWhite,
    ) {
        VaultPinKeypadScaffold(
            title = when {
                confirming -> "Confirm Decoy PIN"
                isReplacing -> "Change Decoy PIN"
                else -> "Set Decoy PIN"
            },
            subtitle = if (confirming) {
                "Re-enter your 4-digit Decoy PIN"
            } else {
                "Must be different from your main Vault PIN"
            },
            enteredCount = entered.length,
            errorText = errorText,
            shakeOffsetX = 0f,
            onDigit = { digit ->
                if (entered.length < 4) {
                    errorText = null
                    val next = entered + digit
                    entered = next
                    if (next.length == 4) {
                        if (!confirming) {
                            if (onMatchesRealPin(next)) {
                                errorText = "Decoy PIN cannot match your main PIN."
                                entered = ""
                            } else {
                                firstPin = next
                                entered = ""
                                confirming = true
                            }
                        } else if (next == firstPin) {
                            onConfirmDecoyPin(next)
                        } else {
                            errorText = "PINs did not match. Try again."
                            entered = ""
                            firstPin = ""
                            confirming = false
                        }
                    }
                }
            },
            onBackspace = {
                if (entered.isNotEmpty()) {
                    entered = entered.dropLast(1)
                    errorText = null
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        )
    }
}

