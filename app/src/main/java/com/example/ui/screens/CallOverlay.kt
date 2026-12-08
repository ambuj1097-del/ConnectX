package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.ui.components.ConnectXAvatar
import com.example.ui.components.formatDuration
import com.example.ui.theme.DangerRed
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Navy850
import com.example.ui.theme.Navy900
import com.example.ui.theme.Navy950
import com.example.ui.viewmodel.ActiveCallUiState
import com.example.ui.viewmodel.CallStage
import com.example.webrtc.WebRtcCallEngine
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

@Composable
fun CallOverlay(
    callState: ActiveCallUiState,
    webRtcEngine: WebRtcCallEngine,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit
) {
    if (callState.stage == CallStage.IDLE) return

    BackHandler {
        if (callState.stage == CallStage.INCOMING) onReject() else onEndCall()
    }

    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        hasCameraPermission = perms[Manifest.permission.CAMERA] ?: hasCameraPermission
        hasAudioPermission = perms[Manifest.permission.RECORD_AUDIO] ?: hasAudioPermission
    }

    LaunchedEffect(callState.stage, callState.isVideo) {
        val needed = buildList {
            if (!hasAudioPermission) add(Manifest.permission.RECORD_AUDIO)
            if (callState.isVideo && !hasCameraPermission) add(Manifest.permission.CAMERA)
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Navy950, Navy900, Color(0xFF062C24))
                )
            )
    ) {
        // Fullscreen remote WebRTC video feed when video call is active
        if (callState.isVideo && callState.stage == CallStage.CONNECTED) {
            WebRtcVideoSurface(
                webRtcEngine = webRtcEngine,
                isLocal = false,
                mirror = false,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Navy950.copy(alpha = 0.65f),
                                Color.Transparent,
                                Navy950.copy(alpha = 0.8f)
                            )
                        )
                    )
            )
        }

        // Local camera Picture-in-Picture feed when camera is enabled
        if (callState.isVideo && callState.isCameraOn && hasCameraPermission && callState.stage != CallStage.INCOMING) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(top = 18.dp, end = 16.dp)
                    .width(106.dp)
                    .height(154.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(2.dp, Emerald500.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                    .background(Navy850)
            ) {
                WebRtcVideoSurface(
                    webRtcEngine = webRtcEngine,
                    isLocal = true,
                    mirror = callState.useFrontCamera,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Emerald500.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = buildString {
                            append(if (callState.isVideo) "WebRTC Video Call" else "WebRTC Voice Call")
                            if (!callState.connectionNote.isNullOrBlank()) {
                                append(" • ")
                                append(callState.connectionNote)
                            }
                        },
                        color = Emerald400,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = callState.contactName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when (callState.stage) {
                        CallStage.INCOMING -> if (callState.isVideo) "Incoming video call..." else "Incoming voice call..."
                        CallStage.OUTGOING -> "Ringing..."
                        CallStage.CONNECTED -> formatDuration(callState.elapsedSec)
                        CallStage.IDLE -> ""
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = Emerald400
                )
            }

            // Center avatar (shown for voice calls, incoming calls, or before connected video)
            if (!callState.isVideo || callState.stage != CallStage.CONNECTED) {
                val pulse = rememberInfiniteTransition(label = "call_pulse")
                val scale by pulse.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.18f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1000),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "ring"
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        if (callState.stage != CallStage.CONNECTED) {
                            Box(
                                modifier = Modifier
                                    .size(164.dp)
                                    .scale(scale)
                                    .clip(CircleShape)
                                    .background(Emerald500.copy(alpha = 0.18f))
                            )
                        }
                        ConnectXAvatar(
                            name = callState.contactName,
                            colorHex = 0xFF10B981,
                            size = 124.dp
                        )
                    }
                    if (!hasAudioPermission || (callState.isVideo && !hasCameraPermission && callState.stage != CallStage.INCOMING)) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                val perms = buildList {
                                    if (!hasAudioPermission) add(Manifest.permission.RECORD_AUDIO)
                                    if (callState.isVideo && !hasCameraPermission) add(Manifest.permission.CAMERA)
                                }.toTypedArray()
                                permissionLauncher.launch(perms)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Navy950)
                        ) {
                            Text("Grant Call Permissions")
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(1.dp))
            }

            // Controls
            if (callState.stage == CallStage.INCOMING) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onReject,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(DangerRed)
                                .testTag("call_reject_button")
                        ) {
                            Icon(Icons.Filled.CallEnd, contentDescription = "Reject call", tint = Color.White, modifier = Modifier.size(32.dp))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Decline", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onAccept,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(Emerald500)
                                .testTag("call_accept_button")
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = "Accept call", tint = Navy950, modifier = Modifier.size(32.dp))
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Accept", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Navy850.copy(alpha = 0.92f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp, horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CallControlPill(
                            icon = if (callState.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            label = if (callState.isMuted) "Unmute" else "Mute",
                            active = callState.isMuted,
                            onClick = onToggleMute,
                            tag = "call_mute_button"
                        )
                        CallControlPill(
                            icon = if (callState.isSpeakerOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            label = "Speaker",
                            active = callState.isSpeakerOn,
                            onClick = onToggleSpeaker,
                            tag = "call_speaker_button"
                        )
                        if (callState.isVideo) {
                            CallControlPill(
                                icon = if (callState.isCameraOn) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                                label = "Camera",
                                active = !callState.isCameraOn,
                                onClick = onToggleCamera,
                                tag = "call_camera_button"
                            )
                            CallControlPill(
                                icon = Icons.Filled.Cameraswitch,
                                label = "Flip",
                                active = false,
                                onClick = onSwitchCamera,
                                tag = "call_flip_camera_button"
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = onEndCall,
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(DangerRed)
                                    .testTag("call_end_button")
                            ) {
                                Icon(Icons.Filled.CallEnd, contentDescription = "End call", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("End", color = Color.White, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(if (active) Emerald500 else Color.White.copy(alpha = 0.14f))
                .testTag(tag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) Navy950 else Color.White
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun WebRtcVideoSurface(
    webRtcEngine: WebRtcCallEngine,
    isLocal: Boolean,
    mirror: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val renderer = remember { SurfaceViewRenderer(context) }

    DisposableEffect(Unit) {
        renderer.init(webRtcEngine.eglContext, null)
        renderer.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
        renderer.setEnableHardwareScaler(true)
        if (isLocal) {
            renderer.setZOrderMediaOverlay(true)
            webRtcEngine.attachLocalSink(renderer)
        } else {
            webRtcEngine.attachRemoteSink(renderer)
        }
        onDispose {
            if (isLocal) {
                webRtcEngine.attachLocalSink(null)
            } else {
                webRtcEngine.attachRemoteSink(null)
            }
            try {
                renderer.release()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(mirror) {
        renderer.setMirror(mirror)
    }

    AndroidView(
        factory = { renderer },
        modifier = modifier
    )
}
