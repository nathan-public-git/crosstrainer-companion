package com.crosstrainer.companion.ui.dashboard

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import com.crosstrainer.companion.BuildConfig
import com.crosstrainer.companion.data.HeartRateConnectionState
import com.crosstrainer.companion.data.HeartRateDevice
import com.crosstrainer.companion.data.FtmsCandidate
import com.crosstrainer.companion.data.FtmsConnectionState
import com.crosstrainer.companion.data.FtmsDiagnosticState
import com.crosstrainer.companion.data.HeartRateSample
import com.crosstrainer.companion.data.DailyHealthMetricsEntry
import com.crosstrainer.companion.data.SavedHeartRateSession
import com.crosstrainer.companion.data.TrainingProfileStore
import com.crosstrainer.companion.data.shouldKeepScreenAwake
import com.crosstrainer.companion.model.HeartRateZone
import com.crosstrainer.companion.model.HeartRateZoneRange
import com.crosstrainer.companion.model.heartRateZone
import com.crosstrainer.companion.model.heartRateZoneRanges
import com.crosstrainer.companion.model.WorkoutMetrics
import com.crosstrainer.companion.ui.theme.CrosstrainerCompanionTheme
import com.crosstrainer.companion.ui.theme.ZoneBelow
import com.crosstrainer.companion.ui.theme.ZoneHigh
import com.crosstrainer.companion.ui.theme.ZoneModerate
import com.crosstrainer.companion.ui.theme.ZoneVigorous
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

@Composable
fun DashboardRoute(viewModel: DashboardViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val ftmsState by viewModel.ftmsState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val keepScreenAwake = shouldKeepScreenAwake(ftmsState)
    DisposableEffect(view, keepScreenAwake) {
        view.keepScreenOn = keepScreenAwake
        onDispose { view.keepScreenOn = false }
    }
    var guidance by remember { mutableStateOf<String?>(null) }
    var ftmsGuidance by remember { mutableStateOf<String?>(null) }
    var pendingScan by remember { mutableStateOf(ScanTarget.HEART_RATE) }
    var showTrainingProfile by rememberSaveable { mutableStateOf(viewModel.shouldPromptForTrainingProfile) }
    var showDailyHealthMetrics by rememberSaveable { mutableStateOf(viewModel.shouldPromptForDailyHealthMetrics) }
    var selectedDestination by rememberSaveable { mutableStateOf(DashboardDestination.DASHBOARD) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                showDailyHealthMetrics = viewModel.shouldPromptForDailyHealthMetrics
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
    fun hasPermissions() = permissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
    fun runPendingScan() {
        when (pendingScan) {
            ScanTarget.HEART_RATE -> viewModel.scanForHeartRateMonitors()
            ScanTarget.CROSS_TRAINER -> viewModel.scanForCrossTrainers()
        }
    }
    val enableBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (viewModel.isBluetoothEnabled) {
            guidance = null
            ftmsGuidance = null
            runPendingScan()
        } else if (pendingScan == ScanTarget.HEART_RATE) guidance = "Bluetooth must be enabled to find your Polar H10."
        else ftmsGuidance = "Bluetooth must be enabled to find the cross trainer."
    }
    val requestPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) {
            guidance = null
            ftmsGuidance = null
            if (viewModel.isBluetoothEnabled) runPendingScan()
            else enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        } else {
            guidance = if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.R) {
                "Android 11 requires location permission to scan for nearby Bluetooth devices."
            } else "Nearby devices permission is required for Bluetooth scanning."
            if (pendingScan == ScanTarget.CROSS_TRAINER) {
                ftmsGuidance = guidance
                guidance = null
            }
        }
    }
    fun beginScan(target: ScanTarget) {
        pendingScan = target
        when {
            !viewModel.isBluetoothAvailable -> guidance = "This device does not support Bluetooth Low Energy."
            !hasPermissions() -> requestPermissions.launch(permissions)
            !viewModel.isBluetoothEnabled -> enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            else -> {
                guidance = null
                ftmsGuidance = null
                runPendingScan()
            }
        }
    }
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(Modifier.fillMaxHeight()) {
                    Text("Crosstrainer Companion", modifier = Modifier.padding(24.dp), style = MaterialTheme.typography.titleLarge)
                    DashboardDestination.entries.forEach { destination ->
                        NavigationDrawerItem(
                            label = { Text(destination.label) },
                            selected = selectedDestination == destination,
                            onClick = {
                                if (destination == DashboardDestination.TRAINING_PROFILE) {
                                    selectedDestination = DashboardDestination.DASHBOARD
                                    showTrainingProfile = true
                                } else selectedDestination = destination
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    HorizontalDivider()
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    ) {
        when (selectedDestination) {
            DashboardDestination.DASHBOARD, DashboardDestination.TRAINING_PROFILE -> DashboardScreen(
                uiState = uiState,
                ftmsState = ftmsState,
                bluetoothGuidance = guidance,
                onScan = { beginScan(ScanTarget.HEART_RATE) },
                onStopScan = viewModel::stopHeartRateScan,
                onConnect = viewModel::connectHeartRateMonitor,
                onDisconnect = viewModel::disconnectHeartRateMonitor,
                onOpenNavigation = { scope.launch { drawerState.open() } },
                ftmsGuidance = ftmsGuidance,
                onFtmsScan = { beginScan(ScanTarget.CROSS_TRAINER) },
                onFtmsStopScan = viewModel::stopCrossTrainerScan,
                onFtmsConnect = viewModel::connectCrossTrainer,
                onFtmsDisconnect = viewModel::disconnectCrossTrainer,
            )
            DashboardDestination.HEART_RATE_TRACKER -> HeartRateTrackerScreen(
                sessions = viewModel.heartRateSessionHistory,
                onOpenNavigation = { scope.launch { drawerState.open() } },
            )
            DashboardDestination.WEIGHT_TRACKER,
            DashboardDestination.BLOOD_SUGAR_TRACKER -> TrackerPlaceholderScreen(
                destination = selectedDestination,
                entries = viewModel.dailyHealthMetricsHistory,
                onEditReading = if (selectedDestination == DashboardDestination.WEIGHT_TRACKER) viewModel::editWeight else viewModel::editBloodSugar,
                onOpenNavigation = { scope.launch { drawerState.open() } },
            )
        }
    }
    if (showTrainingProfile) {
        TrainingProfileDialog(
            savedAge = uiState.profileAge,
            onSave = { age ->
                viewModel.saveTrainingProfile(age)
                showTrainingProfile = false
            },
            onClear = {
                viewModel.clearTrainingProfile()
                showTrainingProfile = false
            },
            onDismiss = {
                viewModel.dismissTrainingProfilePrompt()
                showTrainingProfile = false
            },
        )
    }
    if (showDailyHealthMetrics) {
        DailyHealthMetricsDialog(
            savedWeight = viewModel.todayDailyHealthMetrics.weight,
            savedBloodSugar = viewModel.todayDailyHealthMetrics.bloodSugar,
            onSave = { weight, bloodSugar ->
                viewModel.saveDailyHealthMetrics(weight, bloodSugar)
                showDailyHealthMetrics = false
            },
            onDismiss = {
                viewModel.dismissDailyHealthMetricsPrompt()
                showDailyHealthMetrics = false
            },
        )
    }
}

private enum class ScanTarget { HEART_RATE, CROSS_TRAINER }

private enum class DashboardDestination(val label: String) {
    DASHBOARD("Dashboard"),
    TRAINING_PROFILE("Training Profile"),
    HEART_RATE_TRACKER("Heart Rate Tracker"),
    WEIGHT_TRACKER("Weight Tracker"),
    BLOOD_SUGAR_TRACKER("Blood Sugar Tracker"),
}

@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    ftmsState: FtmsDiagnosticState = FtmsDiagnosticState(),
    modifier: Modifier = Modifier,
    bluetoothGuidance: String? = null,
    onScan: () -> Unit = {},
    onStopScan: () -> Unit = {},
    onConnect: (String) -> Unit = {},
    onDisconnect: () -> Unit = {},
    onOpenNavigation: () -> Unit = {},
    ftmsGuidance: String? = null,
    onFtmsScan: () -> Unit = {},
    onFtmsStopScan: () -> Unit = {},
    onFtmsConnect: (String) -> Unit = {},
    onFtmsDisconnect: () -> Unit = {},
) {
    var zoneGuideMetric by rememberSaveable { mutableStateOf<HeartRateMetric?>(null) }
    Surface(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            val portraitMetricHeight = maxHeight * 0.58f
            if (maxWidth > maxHeight) {
                Column(Modifier.fillMaxSize()) {
                    DashboardHeader(onOpenNavigation)
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        MetricGrid(
                            uiState = uiState,
                            modifier = Modifier.weight(1.6f).fillMaxHeight(),
                            onCurrentHeartRateClick = { zoneGuideMetric = HeartRateMetric.CURRENT },
                            onAverageHeartRateClick = { zoneGuideMetric = HeartRateMetric.AVERAGE },
                        )
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            HeartRateMonitorPanel(
                                uiState = uiState,
                                guidance = bluetoothGuidance,
                                onScan = onScan,
                                onStopScan = onStopScan,
                                onConnect = onConnect,
                                onDisconnect = onDisconnect,
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                            Spacer(Modifier.height(12.dp))
                            CrossTrainerPanel(
                                state = ftmsState,
                                guidance = ftmsGuidance,
                                onScan = onFtmsScan,
                                onStopScan = onFtmsStopScan,
                                onConnect = onFtmsConnect,
                                onDisconnect = onFtmsDisconnect,
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    DashboardHeader(onOpenNavigation)
                    Spacer(Modifier.height(12.dp))
                    MetricGrid(
                        uiState = uiState,
                        modifier = Modifier.fillMaxWidth().height(portraitMetricHeight),
                        onCurrentHeartRateClick = { zoneGuideMetric = HeartRateMetric.CURRENT },
                        onAverageHeartRateClick = { zoneGuideMetric = HeartRateMetric.AVERAGE },
                    )
                    // A stable half-line breathing gap keeps controls clear of the BPM row.
                    Spacer(Modifier.height(8.dp))
                    HeartRateMonitorPanel(
                        uiState = uiState,
                        guidance = bluetoothGuidance,
                        onScan = onScan,
                        onStopScan = onStopScan,
                        onConnect = onConnect,
                        onDisconnect = onDisconnect,
                    )
                    Spacer(Modifier.height(8.dp))
                    CrossTrainerPanel(
                        state = ftmsState,
                        guidance = ftmsGuidance,
                        onScan = onFtmsScan,
                        onStopScan = onFtmsStopScan,
                        onConnect = onFtmsConnect,
                        onDisconnect = onFtmsDisconnect,
                    )
                }
            }
        }
    }
    zoneGuideMetric?.let { metric ->
        HeartRateZoneGuideDialog(uiState = uiState, metric = metric, onDismiss = { zoneGuideMetric = null })
    }
}

private enum class HeartRateMetric(val label: String) {
    CURRENT("Current heart rate"),
    AVERAGE("Average heart rate"),
}

@Composable
private fun MetricGrid(
    uiState: DashboardUiState,
    modifier: Modifier = Modifier,
    onCurrentHeartRateClick: () -> Unit,
    onAverageHeartRateClick: () -> Unit,
) {
    Column(modifier) {
        MetricRow(
            modifier = Modifier.weight(1f),
            firstLabel = "CURRENT CADENCE",
            firstMetric = uiState.currentCadence,
            workoutDurationSeconds = uiState.activeWorkoutDurationSeconds,
            secondLabel = "AVERAGE CADENCE",
            secondMetric = uiState.averageCadence,
        )
        Spacer(Modifier.height(14.dp))
        MetricRow(
            modifier = Modifier.weight(1f),
            firstLabel = "CURRENT HEART RATE",
            firstMetric = uiState.currentHeartRate,
            secondLabel = "AVERAGE HEART RATE",
            secondMetric = uiState.averageHeartRate,
            firstValueColor = zoneColor(uiState.currentHeartRateZone),
            firstDetail = zoneLabel(uiState.currentHeartRateZone, uiState.profileAge),
            onFirstClick = onCurrentHeartRateClick,
            secondValueColor = zoneColor(uiState.averageHeartRateZone),
            secondDetail = zoneLabel(uiState.averageHeartRateZone, uiState.profileAge),
            onSecondClick = onAverageHeartRateClick,
            heartRateSamples = uiState.recentHeartRateSamples,
            profileAge = uiState.profileAge,
        )
    }
}

@Composable
private fun HeartRateMonitorPanel(
    uiState: DashboardUiState,
    guidance: String?,
    onScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("HEART-RATE MONITOR", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    val status = when (uiState.heartRateConnectionState) {
                        HeartRateConnectionState.CONNECTED -> "Connected to ${uiState.connectedDeviceName ?: "monitor"}"
                        HeartRateConnectionState.CONNECTING -> "Connecting…"
                        HeartRateConnectionState.DISCONNECTED -> if (uiState.isScanning) "Scanning nearby…" else "Polar H10 connects without pairing"
                    }
                    Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                when {
                    uiState.heartRateConnectionState != HeartRateConnectionState.DISCONNECTED ->
                        OutlinedButton(onClick = onDisconnect) { Text("Disconnect") }
                    uiState.isScanning -> {
                        CircularProgressIndicator(Modifier.width(24.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = onStopScan) { Text("Stop") }
                    }
                    else -> Button(onClick = onScan) { Text("Scan") }
                }
            }
            val message = guidance ?: uiState.heartRateError
            if (message != null) {
                Spacer(Modifier.height(8.dp))
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            if (uiState.heartRateConnectionState == HeartRateConnectionState.DISCONNECTED) {
                uiState.heartRateDevices.forEach { device ->
                    DeviceRow(device = device, onConnect = onConnect)
                }
                if (uiState.isScanning && uiState.heartRateDevices.isEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Keep the H10 awake and nearby. Devices appear here when found.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun CrossTrainerPanel(
    state: FtmsDiagnosticState,
    guidance: String?,
    onScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("CROSS TRAINER", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    val status = when (state.connectionState) {
                        FtmsConnectionState.CONNECTED -> if (state.currentConsoleRpm != null) {
                            "Live Console RPM from ${state.connectedDeviceName ?: "fitness machine"}"
                        } else "FTMS connected: ${state.connectedDeviceName ?: "fitness machine"}"
                        FtmsConnectionState.CONNECTING -> "Connecting..."
                        FtmsConnectionState.DISCONNECTED -> when {
                            state.isScanning -> "Looking for compatible cross trainers..."
                            state.canReconnect -> "Connection lost: ${state.selectedDeviceName ?: "cross trainer"}"
                            else -> "Ready to connect"
                        }
                    }
                    Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                when {
                    state.connectionState == FtmsConnectionState.CONNECTED -> OutlinedButton(onClick = onDisconnect) { Text("Disconnect") }
                    state.connectionState == FtmsConnectionState.CONNECTING ->
                        OutlinedButton(onClick = onDisconnect) { Text("Cancel") }
                    state.isScanning ->
                        OutlinedButton(onClick = onStopScan) { Text("Stop") }
                    state.canReconnect && state.selectedDeviceAddress != null ->
                        Button(onClick = { onConnect(state.selectedDeviceAddress) }) { Text("Reconnect") }
                    else -> Button(onClick = onScan) { Text("Find cross trainer") }
                }
            }
            val message = guidance ?: state.error
            if (message != null) {
                Spacer(Modifier.height(6.dp))
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            if (state.connectionState == FtmsConnectionState.DISCONNECTED) {
                if (state.canReconnect) {
                    TextButton(onClick = onScan) { Text("Find another cross trainer") }
                }
                if (state.isScanning) {
                    state.candidates.forEach { candidate ->
                        FtmsCandidateRow(candidate, onConnect)
                    }
                }
            }
        }
    }
}

@Composable
private fun FtmsCandidateRow(candidate: FtmsCandidate, onConnect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(candidate.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                Text("FTMS", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
            Text("${candidate.address}  •  ${candidate.rssi} dBm", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(onClick = { onConnect(candidate.address) }) { Text("Connect") }
    }
}

@Composable
private fun FtmsDiagnosticDialog(state: FtmsDiagnosticState, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("FTMS diagnostics") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("${state.connectedDeviceName ?: "Fitness machine"} • read-only inspection", fontWeight = FontWeight.SemiBold)
                Text("No control-point writes or machine commands are issued.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Text("Candidate decoded Console RPM", fontWeight = FontWeight.SemiBold)
                Text(
                    state.currentConsoleRpm?.let { "$it RPM (standard 2AD2 cadence field)" }
                        ?: "Waiting for Indoor Bike Data",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Validate against the E95 console; raw packets remain below.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Text("Fitness Machine Feature (2ACC)", fontWeight = FontWeight.SemiBold)
                Text(state.fitnessMachineFeatureHex ?: "Unavailable or not readable", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(10.dp))
                Text("Key FTMS characteristics", fontWeight = FontWeight.SemiBold)
                CapabilityLine("Cross Trainer Data", "2ACE", state.capabilities.hasCrossTrainerData)
                CapabilityLine("Indoor Bike Data", "2AD2", state.capabilities.hasIndoorBikeData)
                CapabilityLine("Training Status", "2AD3", state.capabilities.hasTrainingStatus)
                CapabilityLine("Fitness Machine Status", "2ADA", state.capabilities.hasFitnessMachineStatus)
                CapabilityLine("Control Point (never written)", "2AD9", state.capabilities.hasControlPoint)
                Spacer(Modifier.height(10.dp))
                Text("Discovered services", fontWeight = FontWeight.SemiBold)
                state.services.forEach { service ->
                    Text(service.uuid.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    service.characteristics.forEach { characteristic ->
                        Text("  ${characteristic.uuid}  [${characteristic.properties.joinToString()}]", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                Text("Raw notifications (newest first, max 40)", fontWeight = FontWeight.SemiBold)
                Text("For parser correlation, record the E95 Console RPM beside these timestamps. RPM meaning/scaling is not assumed yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (state.rawNotifications.isEmpty()) {
                    Text("No safe data/status notifications captured yet. Keep the E95 moving.", style = MaterialTheme.typography.bodySmall)
                } else state.rawNotifications.forEach { entry ->
                    Text(entry, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun CapabilityLine(name: String, shortUuid: String, available: Boolean) {
    Text(
        "${if (available) "✓" else "—"}  $name ($shortUuid)",
        style = MaterialTheme.typography.bodySmall,
        color = if (available) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DeviceRow(device: HeartRateDevice, onConnect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(device.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(device.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(onClick = { onConnect(device.address) }) { Text("Connect") }
    }
}

@Composable
private fun DashboardHeader(onOpenNavigation: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onOpenNavigation) {
            Text("☰", style = MaterialTheme.typography.headlineMedium)
        }
        Spacer(Modifier.width(8.dp))
        Text("Crosstrainer Companion", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TrackerPlaceholderScreen(
    destination: DashboardDestination,
    entries: List<DailyHealthMetricsEntry>,
    onEditReading: (String, Double) -> Unit,
    onOpenNavigation: () -> Unit,
) {
    val isWeight = destination == DashboardDestination.WEIGHT_TRACKER
    var edits by remember(destination) { mutableStateOf<Map<String, Double>>(emptyMap()) }
    var editing by remember(destination) { mutableStateOf<TrackerChartPoint?>(null) }
    val points = entries.mapNotNull { entry ->
        (if (isWeight) entry.weight else entry.bloodSugar)?.let { value ->
            TrackerChartPoint(edits[entry.date] ?: value, entry.date)
        }
    }.takeLast(90)
    val latest = points.lastOrNull()?.value
    val unit = if (isWeight) "lb" else "mmol/L"
    var selectedPoint by remember(points) { mutableStateOf<TrackerChartPoint?>(null) }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(20.dp)) {
            DashboardHeader(onOpenNavigation)
            Spacer(Modifier.height(24.dp))
            Text(destination.label, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                latest?.let { "Latest: ${"%.1f".format(it)} $unit" } ?: "No $unit measurements yet.",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(20.dp))
            TrackerTrendChart(points = points, onPointSelected = { selectedPoint = it })
            Spacer(Modifier.height(12.dp))
            if (points.isNotEmpty()) {
                Text("Tap or drag across the chart to inspect a measurement.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
            }
            Text("Last ${points.size} recorded day${if (points.size == 1) "" else "s"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            selectedPoint?.let { point ->
                Spacer(Modifier.height(8.dp))
                TrackerSelectionDetails(point, unit)
                TextButton(onClick = { editing = point }) { Text("Edit reading") }
            }
        }
    }
    editing?.let { point ->
        var input by remember(point) { mutableStateOf(point.value.toString()) }
        val value = input.toDoubleOrNull()
        val valid = value != null && value.isFinite() && value > 0 && (isWeight || value <= 18)
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit ${if (isWeight) "weight" else "blood sugar"} · ${point.dateLabel}") },
            text = { OutlinedTextField(value = input, onValueChange = { input = it },
                label = { Text(if (isWeight) "Weight (lb)" else "Blood sugar (mmol/L)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = !valid, supportingText = { Text(if (isWeight) "Enter a weight greater than 0." else "Enter a value greater than 0 and at most 18.") }) },
            confirmButton = { TextButton(enabled = valid, onClick = {
                onEditReading(point.dateLabel, value!!)
                edits = edits + (point.dateLabel to value)
                editing = null
            }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun HeartRateTrackerScreen(
    sessions: List<SavedHeartRateSession>,
    onOpenNavigation: () -> Unit,
) {
    val recentSessions = sessions.takeLast(30)
    val points = recentSessions.map { session ->
        TrackerChartPoint(
            value = session.averageBpm.toDouble(),
            dateLabel = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(Date(session.completedAtMillis)),
        )
    }
    val latest = recentSessions.lastOrNull()
    var selectedPoint by remember(points) { mutableStateOf<TrackerChartPoint?>(null) }
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(20.dp).verticalScroll(rememberScrollState()),
        ) {
            DashboardHeader(onOpenNavigation)
            Spacer(Modifier.height(24.dp))
            Text("Heart Rate Tracker", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                latest?.let { "Latest session average: ${it.averageBpm} BPM" } ?: "No completed monitor workouts yet.",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "A session and its duration are saved when you disconnect your heart-rate monitor.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            TrackerTrendChart(points = points, onPointSelected = { selectedPoint = it })
            Spacer(Modifier.height(12.dp))
            if (points.isNotEmpty()) {
                Text("Tap or drag across the chart to inspect a session.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
            }
            Text("Recent session averages (${recentSessions.size})", color = MaterialTheme.colorScheme.onSurfaceVariant)
            selectedPoint?.let { point ->
                Spacer(Modifier.height(8.dp))
                TrackerSelectionDetails(point, "BPM")
            }
            recentSessions.asReversed().forEach { session ->
                HeartRateSessionRow(session)
            }
        }
    }
}

@Composable
private fun HeartRateSessionRow(session: SavedHeartRateSession) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(session.completedAtMillis)),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                session.durationSeconds?.let(::formatSessionDuration) ?: "Duration not recorded",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                formatWorkoutMetrics(session),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("Avg ${session.averageBpm} BPM", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
    }
    HorizontalDivider()
}

private fun formatWorkoutMetrics(session: SavedHeartRateSession): String {
    val metrics = buildList {
        session.maximumBpm?.let { add("Peak HR $it BPM") }
        session.averageRpm?.let { add("Avg $it RPM") }
        session.maximumRpm?.let { add("Peak RPM $it") }
    }
    return metrics.takeIf { it.isNotEmpty() }?.joinToString(" • ")
        ?: "Additional workout metrics not recorded"
}

private fun formatSessionDuration(durationSeconds: Long): String {
    val totalMinutes = durationSeconds / 60
    if (totalMinutes == 0L) return "Under 1 min"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours == 0L) "$totalMinutes min"
    else if (minutes == 0L) "$hours h"
    else "$hours h $minutes min"
}

private data class TrackerChartPoint(val value: Double, val dateLabel: String)

@Composable
private fun TrackerTrendChart(
    points: List<TrackerChartPoint>,
    onPointSelected: (TrackerChartPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val values = points.map { it.value }
    val trendColor = MaterialTheme.colorScheme.primary
    val averageLineColor = MaterialTheme.colorScheme.onSurfaceVariant
    val movingAverageColor = MaterialTheme.colorScheme.tertiary
    val average = values.takeIf { it.isNotEmpty() }?.average()
    val movingAverages = movingAverages(values)
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    fun selectAt(horizontalPosition: Float, chartWidth: Float) {
        if (points.isEmpty() || chartWidth <= 0f) return
        val selection = points.indices.minByOrNull { index ->
            abs(horizontalPosition - chartX(index, points.size, chartWidth))
        }
        selectedIndex = selection
        selection?.let { onPointSelected(points[it]) }
    }
    Card(
        modifier = modifier.fillMaxWidth().height(220.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Box(
            Modifier.fillMaxSize().pointerInput(points) {
                detectDragGestures(
                    onDragStart = { position -> selectAt(position.x, size.width.toFloat()) },
                    onDrag = { change, _ -> selectAt(change.position.x, size.width.toFloat()) },
                )
            },
        ) {
            Canvas(
                Modifier.fillMaxSize().padding(16.dp).pointerInput(points) {
                    detectTapGestures(onTap = { position -> selectAt(position.x, size.width.toFloat()) })
                },
            ) {
                if (values.isEmpty()) return@Canvas
                val minimum = values.minOrNull() ?: return@Canvas
                val maximum = values.maxOrNull() ?: return@Canvas
                val span = maxOf(1.0, maximum - minimum)
                val averageY = size.height - (((average ?: return@Canvas) - minimum) / span * size.height).toFloat()
                drawLine(
                    color = averageLineColor,
                    start = Offset(0f, averageY),
                    end = Offset(size.width, averageY),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
                )
                values.zipWithNext().forEachIndexed { index, (start, end) ->
                    val startX = chartX(index, values.size, size.width)
                    val endX = chartX(index + 1, values.size, size.width)
                    val startY = size.height - ((start - minimum) / span * size.height).toFloat()
                    val endY = size.height - ((end - minimum) / span * size.height).toFloat()
                    drawLine(trendColor, Offset(startX, startY), Offset(endX, endY), 3.dp.toPx(), cap = StrokeCap.Round)
                }
                movingAverages.zipWithNext().forEachIndexed { index, (start, end) ->
                    val startX = chartX(index, movingAverages.size, size.width)
                    val endX = chartX(index + 1, movingAverages.size, size.width)
                    val startY = size.height - ((start - minimum) / span * size.height).toFloat()
                    val endY = size.height - ((end - minimum) / span * size.height).toFloat()
                    drawLine(movingAverageColor, Offset(startX, startY), Offset(endX, endY), 2.dp.toPx(), cap = StrokeCap.Round)
                }
                values.forEachIndexed { index, value ->
                    val point = Offset(
                        chartX(index, values.size, size.width),
                        size.height - ((value - minimum) / span * size.height).toFloat(),
                    )
                    drawCircle(trendColor, radius = 4.dp.toPx(), center = point)
                    if (index == selectedIndex) {
                        drawCircle(movingAverageColor, radius = 9.dp.toPx(), center = point)
                        drawCircle(trendColor, radius = 5.dp.toPx(), center = point)
                    }
                }
            }
            average?.let {
                Text(
                    text = "Average ${"%.1f".format(it)}",
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = averageLineColor,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (movingAverages.size > 1) {
                Text(
                    text = "Moving average",
                    modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = movingAverageColor,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun TrackerSelectionDetails(point: TrackerChartPoint, unit: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Selected measurement", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(point.dateLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${"%.1f".format(point.value)} $unit", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun chartX(index: Int, count: Int, width: Float): Float =
    if (count <= 1) width / 2f else width * index / (count - 1)

private fun movingAverages(values: List<Double>): List<Double> {
    val windowSize = when {
        values.size >= 9 -> 5
        values.size >= 4 -> 3
        else -> 2
    }
    return values.indices.map { index ->
        values.subList(maxOf(0, index - windowSize + 1), index + 1).average()
    }
}

@Composable
private fun MetricRow(
    firstLabel: String,
    firstMetric: MetricValue,
    secondLabel: String,
    secondMetric: MetricValue,
    modifier: Modifier = Modifier,
    firstValueColor: Color? = null,
    firstDetail: String? = null,
    onFirstClick: (() -> Unit)? = null,
    secondValueColor: Color? = null,
    secondDetail: String? = null,
    onSecondClick: (() -> Unit)? = null,
    heartRateSamples: List<HeartRateSample> = emptyList(),
    profileAge: Int? = null,
    workoutDurationSeconds: Long? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MetricCard(firstLabel, firstMetric, Modifier.weight(1f).fillMaxHeight(), firstValueColor, firstDetail, onFirstClick, heartRateSamples, profileAge, workoutDurationSeconds)
        MetricCard(secondLabel, secondMetric, Modifier.weight(1f).fillMaxHeight(), secondValueColor, secondDetail, onSecondClick)
    }
}

@Composable
private fun MetricCard(
    label: String,
    metric: MetricValue,
    modifier: Modifier = Modifier,
    valueColor: Color? = null,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
    heartRateSamples: List<HeartRateSample> = emptyList(),
    profileAge: Int? = null,
    workoutDurationSeconds: Long? = null,
) {
    val cardModifier = if (onClick == null) modifier else modifier
        .clickable(onClick = onClick, role = Role.Button)
        .semantics {
            role = Role.Button
            contentDescription = "$label. Open personalized heart-rate zone guide."
        }
    Card(
        modifier = cardModifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxHeight < 170.dp
            val compressed = maxHeight < 135.dp
            val padding = if (compact) 10.dp else 18.dp
            val valueScale = when {
                compressed -> 0.52f
                compact -> 0.66f
                else -> 1f
            }
            val historyHeight: Dp = when {
                compressed -> 20.dp
                compact -> 34.dp
                else -> 72.dp
            }
            Column(
                modifier = Modifier.fillMaxSize().padding(PaddingValues(padding)),
            ) {
                Text(
                    text = label,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = MaterialTheme.typography.labelMedium.fontSize * if (compact) 0.9f else 1f,
                    ),
                    fontWeight = FontWeight.Bold,
                )
                workoutDurationSeconds?.let { duration ->
                    Spacer(Modifier.height(if (compact) 2.dp else 4.dp))
                    Text(
                        text = formatWorkoutDuration(duration),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = MaterialTheme.typography.displayLarge.fontSize * if (compact) 0.46f else 0.75f,
                        ),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (detail != null) {
                    Spacer(Modifier.height(if (compact) 2.dp else 4.dp))
                    Text(
                        detail,
                        color = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = MaterialTheme.typography.labelSmall.fontSize * if (compact) 0.82f else 1f,
                        ),
                        maxLines = 1,
                    )
                }
                if (heartRateSamples.isNotEmpty()) {
                    Spacer(Modifier.height(if (compact) 3.dp else 8.dp))
                    HeartRateHistoryChart(
                        samples = heartRateSamples,
                        profileAge = profileAge,
                        height = historyHeight,
                    )
                }
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = metric.value,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = MaterialTheme.typography.displayLarge.fontSize * valueScale,
                        ),
                        fontWeight = FontWeight.Bold,
                        color = valueColor ?: MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.width(if (compact) 4.dp else 8.dp))
                    Text(
                        text = metric.unit,
                        modifier = Modifier.padding(bottom = if (compact) 3.dp else 9.dp),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = MaterialTheme.typography.titleMedium.fontSize * if (compact) 0.78f else 1f,
                        ),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

private fun formatWorkoutDuration(durationSeconds: Long): String {
    val minutes = durationSeconds / 60
    val seconds = durationSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}

@Composable
private fun HeartRateHistoryChart(
    samples: List<HeartRateSample>,
    profileAge: Int?,
    height: Dp = 72.dp,
    modifier: Modifier = Modifier,
) {
    val average = samples.map { it.bpm }.average().takeIf { !it.isNaN() }?.toFloat()
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        if (samples.size < 2 || average == null) return@Canvas
        val values = samples.map { it.bpm.toFloat() } + average
        val rawMin = values.minOrNull() ?: return@Canvas
        val rawMax = values.maxOrNull() ?: return@Canvas
        val span = maxOf(20f, rawMax - rawMin + 10f)
        val minimum = (rawMin + rawMax - span) / 2f
        val maximum = minimum + span
        val windowStart = samples.last().recordedAtMillis - HISTORY_WINDOW_MILLIS
        fun point(sample: HeartRateSample): Offset {
            val x = ((sample.recordedAtMillis - windowStart).toFloat() / HISTORY_WINDOW_MILLIS)
                .coerceIn(0f, 1f) * size.width
            val y = size.height - ((sample.bpm - minimum) / (maximum - minimum) * size.height)
            return Offset(x, y)
        }
        val averageY = size.height - ((average - minimum) / (maximum - minimum) * size.height)
        drawLine(
            color = Color.White.copy(alpha = 0.28f),
            start = Offset(0f, averageY),
            end = Offset(size.width, averageY),
            strokeWidth = 1.dp.toPx(),
        )
        samples.zipWithNext().forEach { (start, end) ->
            drawLine(
                color = zoneColor(heartRateZone(end.bpm, profileAge)) ?: Color.White.copy(alpha = 0.65f),
                start = point(start),
                end = point(end),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

private const val HISTORY_WINDOW_MILLIS = 10 * 60 * 1000L

private fun zoneColor(zone: HeartRateZone): Color? = when (zone) {
    HeartRateZone.BELOW_MODERATE -> ZoneBelow
    HeartRateZone.MODERATE -> ZoneModerate
    HeartRateZone.VIGOROUS -> ZoneVigorous
    HeartRateZone.HIGH -> ZoneHigh
    HeartRateZone.UNAVAILABLE, HeartRateZone.NO_PROFILE -> null
}

@Composable
private fun HeartRateZoneGuideDialog(
    uiState: DashboardUiState,
    metric: HeartRateMetric,
    onDismiss: () -> Unit,
) {
    val activeZone = when (metric) {
        HeartRateMetric.CURRENT -> uiState.currentHeartRateZone
        HeartRateMetric.AVERAGE -> uiState.averageHeartRateZone
    }
    val ranges = uiState.profileAge?.let(::heartRateZoneRanges)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Heart-rate zone guide") },
        text = {
            Column {
                if (ranges == null) {
                    Text("Save your age in Training profile to calculate personal BPM ranges. Percentages are shown without inventing thresholds.")
                } else {
                    Text("${metric.label} • Age ${uiState.profileAge} • Estimated max ${uiState.estimatedMaximumHeartRate} BPM")
                }
                Spacer(Modifier.height(12.dp))
                ZONE_ORDER.forEach { zone ->
                    ZoneGuideRow(
                        zone = zone,
                        range = ranges?.first { it.zone == zone },
                        isActive = zone == activeZone,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Colors estimate workout intensity only. They are not medical guidance or a safety assessment.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun ZoneGuideRow(
    zone: HeartRateZone,
    range: HeartRateZoneRange?,
    isActive: Boolean,
) {
    val rowModifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .then(if (isActive) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
        .padding(horizontal = 10.dp, vertical = 8.dp)
    Row(rowModifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(zoneColor(zone) ?: MaterialTheme.colorScheme.onSurface),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(zoneGuideLabel(zone), fontWeight = FontWeight.SemiBold)
            Text(
                range?.let(::formatBpmRange) ?: "Save age to calculate BPM range",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (isActive) Text("ACTIVE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    }
}

private fun zoneGuideLabel(zone: HeartRateZone): String = when (zone) {
    HeartRateZone.BELOW_MODERATE -> "Neutral • Below 50%"
    HeartRateZone.MODERATE -> "Green • 50% to under 70%"
    HeartRateZone.VIGOROUS -> "Yellow • 70% through 85%"
    HeartRateZone.HIGH -> "Red • Above 85%"
    HeartRateZone.UNAVAILABLE, HeartRateZone.NO_PROFILE -> error("Not a display zone")
}

private fun formatBpmRange(range: HeartRateZoneRange): String = when (range.zone) {
    HeartRateZone.BELOW_MODERATE -> "Below ${(range.maximumBpm ?: 0) + 1} BPM"
    HeartRateZone.HIGH -> "${range.minimumBpm}+ BPM"
    else -> "${range.minimumBpm}–${range.maximumBpm} BPM"
}

private val ZONE_ORDER = listOf(
    HeartRateZone.BELOW_MODERATE,
    HeartRateZone.MODERATE,
    HeartRateZone.VIGOROUS,
    HeartRateZone.HIGH,
)

private fun zoneLabel(zone: HeartRateZone, profileAge: Int?): String? = when (zone) {
    HeartRateZone.UNAVAILABLE -> profileAge?.let { "AGE $it • ZONE GUIDE ›" } ?: "ZONE GUIDE ›"
    HeartRateZone.NO_PROFILE -> "NO PROFILE • INTENSITY COLOR OFF"
    HeartRateZone.BELOW_MODERATE -> "BELOW 50% • ZONE GUIDE ›"
    HeartRateZone.MODERATE -> "MODERATE 50–70% • GUIDE ›"
    HeartRateZone.VIGOROUS -> "VIGOROUS 70–85% • GUIDE ›"
    HeartRateZone.HIGH -> "HIGH >85% • ZONE GUIDE ›"
}

@Composable
private fun DailyHealthMetricsDialog(
    savedWeight: Double?,
    savedBloodSugar: Double?,
    onSave: (weight: Double?, bloodSugar: Double?) -> Unit,
    onDismiss: () -> Unit,
) {
    var weight by rememberSaveable(savedWeight) { mutableStateOf(savedWeight?.toString().orEmpty()) }
    var bloodSugar by rememberSaveable(savedBloodSugar) { mutableStateOf(savedBloodSugar?.toString().orEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily check-in") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Save today’s starting measurements for future progress tracking.")
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it; error = null },
                    label = { Text("Weight") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    value = bloodSugar,
                    onValueChange = { bloodSugar = it; error = null },
                    label = { Text("Blood sugar") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = error != null,
                    supportingText = error?.let { message -> { Text(message) } },
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsedWeight = weight.toDoubleOrNull()
                val parsedBloodSugar = bloodSugar.toDoubleOrNull()
                if (bloodSugar.isNotBlank() && (parsedBloodSugar == null || !parsedBloodSugar.isFinite() || parsedBloodSugar <= 0 || parsedBloodSugar > 18)) {
                    error = "Blood sugar must be greater than 0 and at most 18 mmol/L."
                } else if (weight.isNotBlank() && (parsedWeight == null || !parsedWeight.isFinite() || parsedWeight <= 0) ||
                    bloodSugar.isNotBlank() && (parsedBloodSugar == null || parsedBloodSugar <= 0)
                ) {
                    error = "Enter positive values, or leave a measurement blank for now."
                } else if (parsedWeight == null && parsedBloodSugar == null) {
                    error = "Enter at least one measurement, or choose Dismiss."
                } else {
                    onSave(parsedWeight, parsedBloodSugar)
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Dismiss") } },
    )
}

@Composable
private fun TrainingProfileDialog(
    savedAge: Int?,
    onSave: (Int) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var ageText by rememberSaveable(savedAge) { mutableStateOf(savedAge?.toString().orEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Training profile") },
        text = {
            Column {
                Text("Your age estimates exercise-intensity zones using 220 minus age. Colors describe workout intensity only and are not medical guidance.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = ageText,
                    onValueChange = {
                        ageText = it.filter(Char::isDigit).take(3)
                        error = null
                    },
                    label = { Text("Age") },
                    singleLine = true,
                    isError = error != null,
                    supportingText = { Text(error ?: "Adults ${TrainingProfileStore.MINIMUM_AGE}–${TrainingProfileStore.MAXIMUM_AGE}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val age = ageText.toIntOrNull()
                if (age == null) error = "Enter an age to save, or choose Not now."
                else if (age !in TrainingProfileStore.MINIMUM_AGE..TrainingProfileStore.MAXIMUM_AGE) {
                    error = "Enter an age from ${TrainingProfileStore.MINIMUM_AGE} to ${TrainingProfileStore.MAXIMUM_AGE}."
                } else onSave(age)
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (savedAge != null) TextButton(onClick = onClear) { Text("Clear") }
                TextButton(onClick = onDismiss) { Text("Not now") }
            }
        },
    )
}

@Preview(showBackground = true, widthDp = 412, heightDp = 732)
@Composable
private fun DashboardPreview() {
    CrosstrainerCompanionTheme {
        DashboardScreen(
            DashboardUiState.from(WorkoutMetrics()),
        )
    }
}

@Preview(showBackground = true, widthDp = 732, heightDp = 412)
@Composable
private fun DashboardLandscapePreview() {
    CrosstrainerCompanionTheme {
        val now = System.currentTimeMillis()
        DashboardScreen(
            DashboardUiState.from(
                WorkoutMetrics(
                    currentCadenceRpm = 72,
                    averageCadenceRpm = 68,
                    currentHeartRateBpm = 124,
                    averageHeartRateBpm = 118,
                ),
            ).copy(
                profileAge = 40,
                currentHeartRateZone = HeartRateZone.VIGOROUS,
                averageHeartRateZone = HeartRateZone.VIGOROUS,
                recentHeartRateSamples = listOf(
                    HeartRateSample(now - 120_000, 116),
                    HeartRateSample(now - 60_000, 124),
                    HeartRateSample(now, 128),
                ),
                activeWorkoutDurationSeconds = 2_745,
            ),
        )
    }
}
