package com.xplay.media.ui.placeholders

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xplay.media.data.model.MediaScanState
import com.xplay.media.ui.components.GlassBadge
import com.xplay.media.ui.components.XPlayWordmark
import com.xplay.media.ui.theme.BorderGlass
import com.xplay.media.ui.theme.BorderGlassControl
import com.xplay.media.ui.theme.CanvasHome
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.SurfaceGlass
import com.xplay.media.ui.theme.SurfaceGlassControl
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary

@Composable
fun MusicPlaceholderScreen(scanState: MediaScanState) {
    val trackCount = scanState.audioTracks.size
    val subtitle = if (scanState.hasAudioPermission) {
        "$trackCount real audio ${if (trackCount == 1) "track" else "tracks"} scanned from MediaStore. Full Music player, background MediaSessionService & Sleep Timer arrive in Milestone 4."
    } else {
        "Grant local audio permission to scan device tracks. Full Music player & Sleep Timer arrive in Milestone 4."
    }
    DarkGlassTabPlaceholder(
        icon = Icons.Outlined.MusicNote,
        badge = "MILESTONE 4",
        title = "Music",
        subtitle = subtitle,
    )
}

@Composable
fun VaultPlaceholderScreen() {
    DarkGlassTabPlaceholder(
        icon = Icons.Outlined.Lock,
        badge = "MILESTONE 5",
        title = "Private Vault",
        subtitle = "PIN-locked encrypted local storage for hiding sensitive videos arrives in Milestone 5.",
    )
}

@Composable
fun SettingsPlaceholderScreen(scanState: MediaScanState) {
    DarkGlassTabPlaceholder(
        icon = Icons.Outlined.Settings,
        badge = "MILESTONE 4",
        title = "Settings",
        subtitle = "Playback defaults, auto-resume, PiP toggle, Vault PIN, and rescan controls (${scanState.videos.size} videos · ${scanState.videoFolders.size} folders indexed) arrive in Milestone 4.",
    )
}

@Composable
private fun DarkGlassTabPlaceholder(
    icon: ImageVector,
    badge: String,
    title: String,
    subtitle: String,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasHome)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            XPlayWordmark()
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(SurfaceGlass)
                .border(1.dp, BorderGlass, RoundedCornerShape(18.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(SurfaceGlassControl)
                    .border(1.dp, BorderGlassControl, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = PrimaryWhite,
                    modifier = Modifier.size(22.dp),
                )
            }
            GlassBadge(text = badge)
            Text(
                text = title,
                color = PrimaryWhite,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
            )
            Text(
                text = subtitle,
                color = TextSecondary,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
            )
            Text(
                text = "Zero mock items displayed.",
                color = TextMuted,
                fontSize = 12.sp,
            )
        }

        Spacer(modifier = Modifier.height(1.dp))
    }
}
