package com.kinetix.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinetix.app.data.db.ExecutionLogEntity
import com.kinetix.app.ui.theme.AmberAccent
import com.kinetix.app.ui.theme.AmberContainer
import com.kinetix.app.ui.theme.LavenderAccent
import com.kinetix.app.ui.theme.MintAccent
import com.kinetix.app.ui.theme.PrimaryContainer
import com.kinetix.app.ui.theme.PureBlack
import com.kinetix.app.ui.theme.SecondaryContainer
import com.kinetix.app.ui.theme.SurfaceBorder
import com.kinetix.app.ui.theme.SurfaceDark
import com.kinetix.app.ui.theme.TertiaryContainer
import com.kinetix.app.ui.theme.TextPrimary
import com.kinetix.app.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(
    logs: List<ExecutionLogEntity>,
    onClearLogs: () -> Unit
) {
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
    var filter by remember { mutableStateOf("ALL") }
    var expandedId by remember { mutableStateOf<Long?>(null) }

    val filtered = remember(logs, filter) {
        if (filter == "ALL") logs else logs.filter { it.status == filter }
    }

    Surface(color = PureBlack, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "EXECUTION LOGS",
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
                OutlinedButton(
                    onClick = onClearLogs,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    border = BorderStroke(1.dp, SurfaceBorder)
                ) {
                    Text("Clear", color = TextSecondary, fontSize = 11.sp)
                }
            }

            // Status Filter Chips
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 8.dp, bottom = 10.dp)
            ) {
                listOf(
                    "ALL" to "All",
                    "EXECUTED" to "Executed",
                    "MANUAL_RUN" to "Manual",
                    "BUBBLE_MACRO" to "Bubble"
                ).forEach { (key, label) ->
                    val active = filter == key
                    Surface(
                        color = if (active) SecondaryContainer else SurfaceDark,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (active) LavenderAccent.copy(alpha = 0.4f) else SurfaceBorder
                        ),
                        modifier = Modifier.clickable { filter = key }
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color.White else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Text(
                            text = "No ECA executions logged yet.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 24.dp)
                        )
                    }
                }
                items(filtered, key = { it.id }) { log ->
                    val (badgeFg, badgeBg) = when (log.status) {
                        "EXECUTED" -> MintAccent to TertiaryContainer.copy(alpha = 0.8f)
                        "MANUAL_RUN" -> LavenderAccent to PrimaryContainer.copy(alpha = 0.8f)
                        else -> AmberAccent to AmberContainer.copy(alpha = 0.75f)
                    }
                    val isExpanded = expandedId == log.id

                    Surface(
                        color = SurfaceDark,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SurfaceBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { expandedId = if (isExpanded) null else log.id }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        color = badgeBg,
                                        shape = RoundedCornerShape(5.dp),
                                        border = BorderStroke(1.dp, badgeFg.copy(alpha = 0.35f))
                                    ) {
                                        Text(
                                            text = log.status,
                                            color = badgeFg,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = log.workflowId,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.padding(start = 6.dp))
                                Text(
                                    text = formatter.format(Date(log.timestampEpochMs)),
                                    color = TextSecondary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                            }
                            Text(
                                text = log.message,
                                color = TextPrimary,
                                fontSize = 12.sp,
                                maxLines = if (isExpanded) Int.MAX_VALUE else 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
