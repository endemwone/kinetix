package com.kinetix.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinetix.app.data.db.WorkflowWithGraph
import com.kinetix.app.ui.theme.AmberAccent
import com.kinetix.app.ui.theme.AmberContainer
import com.kinetix.app.ui.theme.LavenderAccent
import com.kinetix.app.ui.theme.MintAccent
import com.kinetix.app.ui.theme.MintButton
import com.kinetix.app.ui.theme.OnMint
import com.kinetix.app.ui.theme.OnPrimaryDark
import com.kinetix.app.ui.theme.PrimaryContainer
import com.kinetix.app.ui.theme.PureBlack
import com.kinetix.app.ui.theme.SurfaceBorder
import com.kinetix.app.ui.theme.SurfaceDark
import com.kinetix.app.ui.theme.SurfaceHigh
import com.kinetix.app.ui.theme.TertiaryContainer
import com.kinetix.app.ui.theme.TextPrimary
import com.kinetix.app.ui.theme.TextSecondary
import com.kinetix.app.ui.toDisplayLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkflowsScreen(
    workflows: List<WorkflowWithGraph>,
    onToggle: (String, Boolean) -> Unit,
    onEdit: (WorkflowWithGraph) -> Unit,
    onNewRule: () -> Unit,
    onRunNow: (WorkflowWithGraph) -> Unit,
    onLaunchBubble: (WorkflowWithGraph) -> Unit,
    onDelete: (String) -> Unit
) {
    val activeCount = workflows.count { it.workflow.isEnabled }

    Scaffold(
        containerColor = PureBlack,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNewRule,
                shape = RoundedCornerShape(16.dp),
                containerColor = LavenderAccent,
                contentColor = OnPrimaryDark
            ) {
                Icon(Icons.Default.Add, contentDescription = "New Profile")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "PROFILES & TASKS",
                        color = TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "$activeCount active",
                        color = TextSecondary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }
            }

            items(workflows, key = { it.workflow.id }) { item ->
                Surface(
                    color = SurfaceDark,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (item.workflow.isEnabled) SurfaceBorder else SurfaceBorder.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = item.workflow.name,
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = item.workflow.description,
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp
                                )
                            }
                            Switch(
                                checked = item.workflow.isEnabled,
                                onCheckedChange = { onToggle(item.workflow.id, it) }
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val trigLabel = item.triggers.firstOrNull()?.toDisplayLabel() ?: "When: Manual"
                            EcaPill(trigLabel, LavenderAccent, PrimaryContainer.copy(alpha = 0.4f))

                            item.conditions.firstOrNull()?.let { cond ->
                                EcaPill(cond.toDisplayLabel(), AmberAccent, AmberContainer.copy(alpha = 0.4f))
                            }

                            val steps = item.actions.size
                            EcaPill(
                                "Then: $steps ${if (steps == 1) "step" else "steps"}",
                                MintAccent,
                                TertiaryContainer.copy(alpha = 0.4f)
                            )
                        }

                        Spacer(Modifier.height(12.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { onRunNow(item) },
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MintButton,
                                    contentColor = OnMint
                                )
                            ) {
                                Text("Run ▶", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { onLaunchBubble(item) },
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceHigh),
                                border = BorderStroke(1.dp, SurfaceBorder)
                            ) {
                                Text("Bubble", color = TextPrimary, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { onEdit(item) },
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.outlinedButtonColors(containerColor = SurfaceHigh),
                                border = BorderStroke(1.dp, SurfaceBorder)
                            ) {
                                Text("Edit", color = TextPrimary, fontSize = 12.sp)
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(
                                onClick = { onDelete(item.workflow.id) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Delete",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(64.dp)) }
        }
    }
}

@Composable
private fun EcaPill(label: String, fg: Color, bg: Color) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}
