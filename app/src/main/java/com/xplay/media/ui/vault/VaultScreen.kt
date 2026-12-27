@file:OptIn(ExperimentalMaterial3Api::class)

package com.xplay.media.ui.vault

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.RestoreFromTrash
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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

/**
 * Real PIN-locked encrypted Private Vault screen (Matte OLED Dark aesthetic).
 * Uses Android Keystore AES-256-GCM encryption via VaultManager and PBKDF2-HMAC-SHA256 PIN hashing.
 */
@Composable
fun VaultScreen(
    isPinConfigured: Boolean,
    isUnlocked: Boolean,
    isBusy: Boolean,
    vaultItems: List<VaultItemEntity>,
    availableVideos: List<VideoItem>,
    availableAudio: List<AudioItem>,
    onSetPin: (String) -> Unit,
    onVerifyPin: (String) -> Boolean,
    onUnlocked: () -> Unit,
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
    var showAddPicker by remember { mutableStateOf(false) }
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

            !isUnlocked -> {
                VaultPinLockView(
                    onVerifyPin = onVerifyPin,
                    onSuccess = onUnlocked,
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
                                text = "Private Vault · ${vaultItems.size} ${if (vaultItems.size == 1) "file" else "files"}",
                                color = TextMuted,
                                fontSize = 12.5.sp,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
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

                    if (isBusy) {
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

                    if (vaultItems.isEmpty()) {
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
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(vaultItems, key = { it.id }) { item ->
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

    if (showAddPicker) {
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
    onVerifyPin: (String) -> Boolean,
    onSuccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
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
                    if (onVerifyPin(next)) {
                        entered = ""
                        onSuccess()
                    } else {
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
fun VaultPinKeypadScaffold(
    title: String,
    subtitle: String,
    enteredCount: Int,
    errorText: String?,
    shakeOffsetX: Float,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = XPlayThemeValues.tokens.accent
    val rows = remember {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "DEL"),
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
                            "" -> Spacer(modifier = Modifier.size(68.dp))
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
