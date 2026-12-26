package com.xplay.media

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xplay.media.data.model.MediaScanState
import com.xplay.media.data.permission.MediaPermissionHelper
import com.xplay.media.ui.theme.AccentRed
import com.xplay.media.ui.theme.BorderGlass
import com.xplay.media.ui.theme.CanvasHome
import com.xplay.media.ui.theme.DividerSubtle
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.SurfaceGlass
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Milestone 1 minimal obsidian verification shell.
 * Full Home Screen & Video Detail UI will be implemented in Milestone 2.
 */
class MainActivity : ComponentActivity() {

    private val repository by lazy { (application as XPlayApp).mediaRepository }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        setContent {
            XPlayTheme {
                val scanState by repository.state.collectAsStateWithLifecycle()
                var permissionRequested by remember { mutableStateOf(false) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) {
                    repository.refreshPermissionStatus(triggerScanIfGranted = true)
                }

                LaunchedEffect(Unit) {
                    if (!scanState.hasAllPermissions && !permissionRequested) {
                        permissionRequested = true
                        permissionLauncher.launch(MediaPermissionHelper.requiredPermissions())
                    }
                }

                Milestone1VerificationScreen(
                    state = scanState,
                    onRequestPermission = {
                        permissionLauncher.launch(MediaPermissionHelper.requiredPermissions())
                    },
                    onOpenAppSettings = {
                        startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", packageName, null),
                            ),
                        )
                    },
                    onRescan = { repository.rescan() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Catch permission changes made in system Settings.
        repository.refreshPermissionStatus(triggerScanIfGranted = true)
    }
}

@Composable
private fun Milestone1VerificationScreen(
    state: MediaScanState,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRescan: () -> Unit,
) {
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(CanvasHome)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Brand wordmark matching XPlay•
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "XPlay",
                    color = PrimaryWhite,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                )
                Box(
                    modifier = Modifier
                        .offset(x = 2.dp, y = (-8).dp)
                        .size(6.dp)
                        .background(AccentRed, CircleShape),
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "M1 DATA CHECK",
                    color = AccentRed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                )
            }
        }

        item {
            Text(
                text = "Local MediaStore Scanner & Room DB",
                color = TextSecondary,
                fontSize = 14.sp,
            )
        }

        // Single consolidated dark glass status card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceGlass, RoundedCornerShape(16.dp))
                    .border(1.dp, BorderGlass, RoundedCornerShape(16.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                StatusRow(
                    label = "Permission",
                    value = when {
                        state.hasAllPermissions -> "Granted (Video + Audio)"
                        state.hasVideoPermission -> "Video only"
                        state.hasAudioPermission -> "Audio only"
                        else -> "Required"
                    },
                    valueColor = if (state.hasAnyPermission) PrimaryWhite else AccentRed,
                )

                HorizontalDivider(color = DividerSubtle)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    MetricBlock(label = "Videos", value = state.videos.size.toString())
                    MetricBlock(label = "Folders", value = state.videoFolders.size.toString())
                    MetricBlock(label = "Audio", value = state.audioTracks.size.toString())
                }

                HorizontalDivider(color = DividerSubtle)

                StatusRow(
                    label = "Room DB Sync",
                    value = when {
                        state.isScanning -> "Scanning…"
                        state.isDbSynced && state.lastScannedAtMs > 0L ->
                            "Synced ${timeFormatter.format(Date(state.lastScannedAtMs))}"
                        else -> "Waiting"
                    },
                )

                state.errorMessage?.let { error ->
                    Text(
                        text = error,
                        color = AccentRed,
                        fontSize = 12.sp,
                    )
                }

                if (!state.hasAllPermissions) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = onRequestPermission,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryWhite,
                                contentColor = OnPrimaryBlack,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Text(
                                text = "Allow Media Access",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                            )
                        }
                        TextButton(onClick = onOpenAppSettings) {
                            Text(
                                text = "Settings",
                                color = TextSecondary,
                                fontSize = 13.sp,
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onRescan,
                        enabled = !state.isScanning,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryWhite,
                            contentColor = OnPrimaryBlack,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        if (state.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = OnPrimaryBlack,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Text(
                            text = if (state.isScanning) "Scanning MediaStore…" else "Rescan MediaStore",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }

        // Real scanned folders preview list
        if (state.hasVideoPermission) {
            item {
                Text(
                    text = "Scanned Folders",
                    color = PrimaryWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (state.videoFolders.isEmpty() && !state.isScanning) {
                item {
                    Text(
                        text = "No local videos found on this device. Zero mock media loaded.",
                        color = TextMuted,
                        fontSize = 13.sp,
                    )
                }
            } else {
                items(
                    items = state.videoFolders,
                    key = { it.bucketId },
                ) { folder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceGlass, RoundedCornerShape(12.dp))
                            .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = folder.bucketName,
                                color = PrimaryWhite,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = folder.formattedSummary,
                                color = TextMuted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusRow(
    label: String,
    value: String,
    valueColor: Color = TextSecondary,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = TextMuted,
            fontSize = 13.sp,
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun MetricBlock(label: String, value: String) {
    Column {
        Text(
            text = value,
            color = PrimaryWhite,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            color = TextMuted,
            fontSize = 12.sp,
        )
    }
}
