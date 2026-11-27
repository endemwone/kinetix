package com.kinetix.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinetix.app.ui.EngineUiState
import com.kinetix.app.ui.theme.AmberAccent
import com.kinetix.app.ui.theme.LavenderAccent
import com.kinetix.app.ui.theme.MintAccent
import com.kinetix.app.ui.theme.MintButton
import com.kinetix.app.ui.theme.OnMint
import com.kinetix.app.ui.theme.OnPrimaryDark
import com.kinetix.app.ui.theme.PureBlack
import com.kinetix.app.ui.theme.RedAlert
import com.kinetix.app.ui.theme.SurfaceBorder
import com.kinetix.app.ui.theme.SurfaceDark
import com.kinetix.app.ui.theme.SurfaceHigh
import com.kinetix.app.ui.theme.SurfaceHighest
import com.kinetix.app.ui.theme.TextPrimary
import com.kinetix.app.ui.theme.TextSecondary

@Composable
fun EngineStatusScreen(
    state: EngineUiState,
    onStartEngine: () -> Unit,
    onStopEngine: () -> Unit,
    onRequestShizuku: () -> Unit,
    onRefresh: () -> Unit
) {
    Surface(color = PureBlack, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "ENGINE & MEMORY TELEMETRY",
                color = TextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp
            )

            StatusCard("ECA Foreground Service (:engine)") {
                Text(
                    text = if (state.isEngineRunning) "RUNNING (PID ${state.enginePid})" else "STOPPED",
                    color = if (state.isEngineRunning) MintAccent else RedAlert,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "UI Process PID: ${state.uiPid} • Isolated from :engine",
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = if (state.isEngineRunning) onStopEngine else onStartEngine,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.isEngineRunning) RedAlert else MintButton,
                            contentColor = if (state.isEngineRunning) Color.White else OnMint
                        )
                    ) {
                        Text(
                            if (state.isEngineRunning) "Stop :engine" else "Start :engine",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    OutlinedButton(
                        onClick = onRefresh,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceHigh),
                        border = BorderStroke(1.dp, SurfaceBorder)
                    ) {
                        Text("Refresh", color = TextPrimary, fontSize = 12.sp)
                    }
                }
            }

            StatusCard("Android 17 MemoryLimiter (<50 MB Budget)") {
                val engineRatio = (state.engineHeapMb / 50.0).toFloat().coerceIn(0f, 1f)
                val pct = (engineRatio * 100).toInt()
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = ":engine Heap: %.2f MB / 50.00 MB".format(state.engineHeapMb),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "$pct%",
                        color = MintAccent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { engineRatio },
                    color = if (state.engineHeapMb < 50.0) MintButton else RedAlert,
                    trackColor = SurfaceHighest,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = ":ui Heap: %.2f MB (released when UI closes)".format(state.uiHeapMb),
                    color = TextSecondary,
                    fontSize = 11.sp
                )
                Text(
                    text = "REASON_LOW_MEMORY Exits: ${state.lowMemoryExitCount} • Last: ${state.lastExitReason}",
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }

            StatusCard("Privileged Execution (Shizuku)") {
                Text(
                    text = when {
                        state.shizukuPermitted -> "Shizuku Service Active (UID 2000)"
                        state.shizukuAlive -> "Binder Alive — Permission Required"
                        else -> "Shizuku Service Offline"
                    },
                    color = if (state.shizukuPermitted) MintAccent else AmberAccent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                if (!state.shizukuPermitted) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onRequestShizuku,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(containerColor = LavenderAccent, contentColor = OnPrimaryDark)
                    ) {
                        Text("Request Shizuku Permission", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusCard(title: String, content: @Composable () -> Unit) {
    Surface(
        color = SurfaceDark,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SurfaceBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}
