package com.kinetix.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.kinetix.app.data.db.WorkflowWithGraph
import com.kinetix.app.ui.screens.EngineStatusScreen
import com.kinetix.app.ui.screens.LogsScreen
import com.kinetix.app.ui.screens.RuleBuilderScreen
import com.kinetix.app.ui.screens.WorkflowsScreen
import com.kinetix.app.ui.theme.KinetixTheme
import com.kinetix.app.ui.theme.LavenderAccent
import com.kinetix.app.ui.theme.MintAccent
import com.kinetix.app.ui.theme.Obsidian
import com.kinetix.app.ui.theme.OnPrimaryDark
import com.kinetix.app.ui.theme.PureBlack
import com.kinetix.app.ui.theme.RedAlert
import com.kinetix.app.ui.theme.SecondaryContainer
import com.kinetix.app.ui.theme.SurfaceBorder
import com.kinetix.app.ui.theme.TertiaryContainer
import com.kinetix.app.ui.theme.TextPrimary
import com.kinetix.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KinetixTheme {
                val context = LocalContext.current
                val notifLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) {}
                LaunchedEffect(Unit) {
                    if (ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                val vm: KinetixViewModel = viewModel()
                val workflows by vm.workflows.collectAsState()
                val logs by vm.logs.collectAsState()
                val engineState by vm.engineState.collectAsState()

                val navController = rememberNavController()
                var currentRoute by remember { mutableStateOf("workflows") }
                var editingWorkflow by remember { mutableStateOf<WorkflowWithGraph?>(null) }
                var builderSaveAction by remember { mutableStateOf<(() -> Unit)?>(null) }
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()

                val navColors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = Color.White,
                    indicatorColor = SecondaryContainer,
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary
                )

                Scaffold(
                    containerColor = PureBlack,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        Surface(
                            color = Obsidian,
                            border = BorderStroke(1.dp, SurfaceBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Obsidian)
                                .statusBarsPadding()
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "KINETIX",
                                        color = Color.White,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.2.sp
                                    )
                                    Surface(
                                        color = if (engineState.isEngineRunning) TertiaryContainer.copy(alpha = 0.45f) else SurfaceBorder,
                                        shape = CircleShape,
                                        border = BorderStroke(
                                            1.dp,
                                            if (engineState.isEngineRunning) MintAccent.copy(alpha = 0.4f) else RedAlert.copy(alpha = 0.5f)
                                        ),
                                        modifier = Modifier.clickable {
                                            vm.refreshEngineStatus()
                                            currentRoute = "engine"
                                            navController.navigate("engine") { launchSingleTop = true }
                                        }
                                    ) {
                                        Text(
                                            text = if (engineState.isEngineRunning) {
                                                "● :engine %.1f MB".format(engineState.engineHeapMb)
                                            } else {
                                                "● :engine STOPPED"
                                            },
                                            color = if (engineState.isEngineRunning) MintAccent else RedAlert,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                if (currentRoute == "builder") {
                                    Button(
                                        onClick = { builderSaveAction?.invoke() },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = LavenderAccent,
                                            contentColor = OnPrimaryDark
                                        )
                                    ) {
                                        Text("Save", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            workflows.firstOrNull()?.let { wf ->
                                                vm.launchMacroBubble(wf)
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Pinned Bubble for '${wf.workflow.name}'")
                                                }
                                            }
                                        },
                                        modifier = Modifier
                                            .size(34.dp)
                                            .background(SecondaryContainer.copy(alpha = 0.7f), CircleShape)
                                    ) {
                                        Icon(
                                            Icons.Default.Notifications,
                                            contentDescription = "Pin App Bubble",
                                            tint = LavenderAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    bottomBar = {
                        NavigationBar(containerColor = Obsidian) {
                            NavigationBarItem(
                                selected = currentRoute == "workflows",
                                onClick = {
                                    currentRoute = "workflows"
                                    navController.navigate("workflows") { launchSingleTop = true }
                                },
                                colors = navColors,
                                icon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
                                label = { Text("Profiles") }
                            )
                            NavigationBarItem(
                                selected = currentRoute == "builder",
                                onClick = {
                                    currentRoute = "builder"
                                    navController.navigate("builder") { launchSingleTop = true }
                                },
                                colors = navColors,
                                icon = { Icon(Icons.Default.Build, contentDescription = null) },
                                label = { Text("Builder") }
                            )
                            NavigationBarItem(
                                selected = currentRoute == "engine",
                                onClick = {
                                    vm.refreshEngineStatus()
                                    currentRoute = "engine"
                                    navController.navigate("engine") { launchSingleTop = true }
                                },
                                colors = navColors,
                                icon = { Icon(Icons.Default.Info, contentDescription = null) },
                                label = { Text("Engine") }
                            )
                            NavigationBarItem(
                                selected = currentRoute == "logs",
                                onClick = {
                                    vm.refreshLogs()
                                    currentRoute = "logs"
                                    navController.navigate("logs") { launchSingleTop = true }
                                },
                                colors = navColors,
                                icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                                label = { Text("Logs") }
                            )
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = "workflows",
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        composable("workflows") {
                            WorkflowsScreen(
                                workflows = workflows,
                                onToggle = vm::toggleWorkflow,
                                onEdit = { wf ->
                                    editingWorkflow = wf
                                    currentRoute = "builder"
                                    navController.navigate("builder") { launchSingleTop = true }
                                },
                                onNewRule = {
                                    editingWorkflow = null
                                    currentRoute = "builder"
                                    navController.navigate("builder") { launchSingleTop = true }
                                },
                                onRunNow = { wf ->
                                    vm.runWorkflowNow(wf.workflow.id)
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Executed '${wf.workflow.name}'")
                                    }
                                },
                                onLaunchBubble = { wf ->
                                    vm.launchMacroBubble(wf)
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Bubble launched for '${wf.workflow.name}'")
                                    }
                                },
                                onDelete = vm::deleteWorkflow
                            )
                        }
                        composable("builder") {
                            RuleBuilderScreen(
                                editingWorkflow = editingWorkflow,
                                registerSaveAction = { action -> builderSaveAction = action },
                                onSave = { id, name, desc, tType, tCfg, cType, cCfg, drafts ->
                                    vm.saveRule(id, name, desc, tType, tCfg, cType, cCfg, drafts)
                                    editingWorkflow = null
                                    currentRoute = "workflows"
                                    navController.navigate("workflows") { launchSingleTop = true }
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Saved '$name' to :engine")
                                    }
                                }
                            )
                        }
                        composable("engine") {
                            EngineStatusScreen(
                                state = engineState,
                                onStartEngine = vm::startEngine,
                                onStopEngine = vm::stopEngine,
                                onRequestShizuku = vm::requestShizukuPermission,
                                onRefresh = vm::refreshEngineStatus
                            )
                        }
                        composable("logs") {
                            LogsScreen(
                                logs = logs,
                                onClearLogs = vm::clearLogs
                            )
                        }
                    }
                }
            }
        }
    }
}
