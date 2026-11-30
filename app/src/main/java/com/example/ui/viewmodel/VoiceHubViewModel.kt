package com.example.ui.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.PreferencesRepository
import com.example.data.local.StripFeatureStore
import com.example.data.local.UserPreferences
import com.example.data.model.AppSettingsBackup
import com.example.data.model.AutoTimerRule
import com.example.data.model.BackupPayload
import com.example.data.model.ClapStatus
import com.example.data.model.CommandStep
import com.example.data.model.ConnectionMode
import com.example.data.model.ConnectionState
import com.example.data.model.ControlDeviceKey
import com.example.data.model.ControlSlot
import com.example.data.model.ControlSlotResolver
import com.example.data.model.CurrentProtectionConfig
import com.example.data.model.DeviceInfo
import com.example.data.model.DeviceLiveState
import com.example.data.model.DeviceStateInference
import com.example.data.model.DeviceStateSource
import com.example.data.model.DirectStripServerState
import com.example.data.model.FullAppBackupPayload
import com.example.data.model.HeardEntry
import com.example.data.model.IrLearnStatus
import com.example.data.model.IrPinConfig
import com.example.data.model.IrSignal
import com.example.data.model.LogEntry
import com.example.data.model.LogLevel
import com.example.data.model.MicStatus
import com.example.data.model.PowerAutomationRule
import com.example.data.model.RelayMappingMode
import com.example.data.model.SaveCommandRequest
import com.example.data.model.SmartTimerOutletConfig
import com.example.data.model.StateActionEffect
import com.example.data.model.StepType
import com.example.data.model.StripConnectionMode
import com.example.data.model.StripFeatureConfig
import com.example.data.model.StripLayoutMode
import com.example.data.model.StripRoom
import com.example.data.model.StripSchedule
import com.example.data.model.StripStatus
import com.example.data.model.StripSubRoute
import com.example.data.model.VoiceCommand
import com.example.data.model.VoltageProtectionConfig
import com.example.data.remote.AppUpdateChecker
import com.example.data.remote.AppUpdateInfo
import com.example.data.remote.DirectStripServer
import com.example.data.remote.DiscoveredEspDevice
import com.example.data.remote.EspDiscoveryManager
import com.example.data.remote.HttpStatusException
import com.example.data.remote.MqttClientManager
import com.example.data.remote.MqttConfig
import com.example.data.remote.MttlProtocolParser
import com.example.data.remote.UpdateRateLimitException
import com.example.data.remote.VoiceHubRepository
import com.example.service.DirectStripNotifications
import com.example.service.DirectStripService
import com.example.shortcuts.AppShortcutSyncManager
import com.example.ui.theme.AppLanguage
import com.example.ui.theme.ArabicStrings
import com.example.ui.theme.EnglishStrings
import com.example.ui.theme.ThemeMode
import com.example.widget.VoiceHubWidgetUpdater
import com.example.widget.WidgetDeviceSnapshot
import com.example.widget.WidgetSnapshot
import com.example.widget.WidgetSnapshotStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class AppTab(val route: String) {
  CONTROL("control"),
  COMMANDS("commands"),
  STRIP("strip"),
  MAINTENANCE("maintenance"),
}

enum class MaintSubTab(val label: String) {
  LOG("Serial Log"),
  DEVICE("Device"),
  IR("IR Remote"),
  MIC("Microphone"),
  BACKUP("Backup"),
}

@Immutable
data class PendingOutlet(
  val wantOn: Boolean,
  val timestampMs: Long,
)

@Immutable
data class ToastEvent(
  val message: String,
  val isError: Boolean = false,
)

@Immutable
sealed class UpdateCheckStatus {
  @Immutable
  data class Available(val info: AppUpdateInfo) : UpdateCheckStatus()

  @Immutable
  data class UpToDate(val versionName: String) : UpdateCheckStatus()

  @Immutable
  data class Error(val message: String) : UpdateCheckStatus()
}

@Immutable
sealed class ApkDownloadState {
  data object Idle : ApkDownloadState()

  @Immutable
  data class Downloading(
    val downloadId: Long,
    val progressPercent: Int,
    val downloadedBytes: Long,
    val totalBytes: Long,
  ) : ApkDownloadState()

  @Immutable
  data class Completed(
    val downloadId: Long,
    val fileName: String,
  ) : ApkDownloadState()

  @Immutable
  data class Failed(val reason: String) : ApkDownloadState()
}

@Immutable
data class VoiceHubUiState(
  val prefsLoaded: Boolean = false,
  val prefs: UserPreferences = UserPreferences(),
  val activeTab: AppTab = AppTab.CONTROL,
  val activeMaintSubTab: MaintSubTab = MaintSubTab.LOG,
  val connectionState: ConnectionState = ConnectionState.UNCONFIGURED,
  val deviceInfo: DeviceInfo? = null,
  val commands: List<VoiceCommand> = emptyList(),
  val resolvedSlots: Map<ControlSlot, Int> = emptyMap(),
  val stripStatus: StripStatus? = null,
  val stripConfig: StripFeatureConfig = StripFeatureConfig(),
  val directStripState: DirectStripServerState = DirectStripServerState(),
  val stripSubRoute: StripSubRoute = StripSubRoute.NONE,
  val autoTimerRemainingSec: Map<Int, Int> = emptyMap(),
  val pendingOutlets: Map<Int, PendingOutlet> = emptyMap(),
  val busyDevices: Set<String> = emptySet(),
  val isTogglingRelays: Boolean = false,
  val flashedDevices: Set<String> = emptySet(),
  val flashedPcSlot: ControlSlot? = null,
  val isKillingAll: Boolean = false,
  val stripRawDiagnostic: String? = null,
  // Commands Tab
  val commandSearchQuery: String = "",
  val heardOpen: Boolean = false,
  val heardEnabled: Boolean = false,
  val heardEntries: List<HeardEntry> = emptyList(),
  // IR
  val irSignals: List<IrSignal> = emptyList(),
  val irPins: IrPinConfig = IrPinConfig(),
  val irLearnStatus: IrLearnStatus = IrLearnStatus(),
  val irLearnSecondsLeft: Int = 0,
  // Mic & Clap
  val micStatus: MicStatus? = null,
  val clapStatus: ClapStatus? = null,
  val isTogglingClap: Boolean = false,
  // Backup Restore
  val isRestoringBackup: Boolean = false,
  // Serial Log
  val logEntries: List<LogEntry> = emptyList(),
  val logPaused: Boolean = false,
  val logAutoScroll: Boolean = true,
  val logSearchQuery: String = "",
  val logFilterLevel: LogLevel = LogLevel.ALL,
  // Settings / Test
  val isTestingConnection: Boolean = false,
  val connectionTestResult: String? = null,
  // Remote MQTT
  val mqttBrokerConnected: Boolean = false,
  val mqttHubOnline: Boolean = false,
  val isTestingMqtt: Boolean = false,
  val mqttTestResult: String? = null,
  // Real-time Relay & Inferred Device States
  val liveRelayStates: Map<Int, Boolean> = emptyMap(),
  val deviceLiveStates: Map<ControlDeviceKey, DeviceLiveState> = emptyMap(),
  // App Updates
  val isCheckingUpdate: Boolean = false,
  val updateCheckStatus: UpdateCheckStatus? = null,
  val pendingUpdateDialog: AppUpdateInfo? = null,
  val apkDownloadState: ApkDownloadState = ApkDownloadState.Idle,
  // LAN Auto Discovery
  val isScanningLan: Boolean = false,
  val discoveredDevices: List<DiscoveredEspDevice> = emptyList(),
  val lanScanCompletedEmpty: Boolean = false,
) {
  val isRemoteMode: Boolean
    get() = prefs.connectionMode == ConnectionMode.REMOTE

  val isDirectStripMode: Boolean
    get() = stripConfig.connectionMode == StripConnectionMode.DIRECT_LAN

  val activeStripStatus: StripStatus?
    get() = if (isDirectStripMode) directStripState.stripStatus else stripStatus
}

private fun UserPreferences.toMqttConfig(): MqttConfig =
  MqttConfig(
    host = mqttHost,
    port = mqttPort,
    username = mqttUser,
    password = mqttPass,
    prefix = mqttPrefix,
  )

class VoiceHubViewModel(application: Application) : AndroidViewModel(application) {

  private val prefsRepo = PreferencesRepository(application.applicationContext)
  private val featureStore = StripFeatureStore(application.applicationContext)
  private val widgetStore = WidgetSnapshotStore(application.applicationContext)
  private val repo = VoiceHubRepository()
  private val mqtt = MqttClientManager()
  private val automationEngine = StripAutomationEngine()
  private val updateChecker = AppUpdateChecker()
  private var autoUpdateChecked = false
  private var downloadMonitorJob: Job? = null

  private val _uiState = MutableStateFlow(VoiceHubUiState())
  val uiState: StateFlow<VoiceHubUiState> = _uiState.asStateFlow()

  private val _toastChannel = Channel<ToastEvent>(Channel.BUFFERED)
  val toastEvents = _toastChannel.receiveAsFlow()

  private val logIdGen = AtomicLong(1L)
  private var logSinceCursor = 0L
  private var logCarryBuffer = ""
  private var lastTimeSyncMs = 0L
  private var irLearnDeadlineMs = 0L
  private var consecutiveLocalFailures = 0
  private var lastStripFetchMs = 0L
  private var lastCommandsFetchMs = 0L
  private var lastDeviceFetchMs = 0L
  private var lastIrFetchMs = 0L
  private var lastEnergySampleMs = 0L
  private var lastClapToggleMs = 0L
  private var lastClapFetchMs = 0L

  private var pollJob: Job? = null
  private var tabFetchJob: Job? = null
  private var irLearnPollJob: Job? = null
  private var autoSwitchJob: Job? = null
  private var lanScanJob: Job? = null
  private val isAppForeground = MutableStateFlow(true)

  private val connectivityManager =
    application.applicationContext.getSystemService(ConnectivityManager::class.java)
  private var networkCallback: ConnectivityManager.NetworkCallback? = null
  private var manualModeOverrideUntilNetworkChange: ConnectionMode? = null
  private var lastNetworkKey: String? = null

  private var lastConnectionOnlineSinceMs: Long = 0L
  private var suppressDisconnectAlertUntilMs: Long = 0L
  private var lastDisconnectAlertSentMs: Long = 0L
  private var prevConnStateForAlert: ConnectionState = ConnectionState.UNCONFIGURED
  private val prevOutletHealthy = BooleanArray(4) { true }
  private val lastFaultAlertMs = LongArray(4) { 0L }

  private val peakOutletWatts = mutableMapOf<Int, Float>()
  private val logInferredDeviceStates = mutableMapOf<ControlDeviceKey, Boolean>()
  private val deviceStateSources = mutableMapOf<ControlDeviceKey, DeviceStateSource>()
  private val lastAppDeviceTriggerMs = mutableMapOf<ControlDeviceKey, Long>()
  private var initialLogReplayed = false

  init {
    DirectStripNotifications.ensureChannels(application.applicationContext)
    registerNetworkMonitoring()
    viewModelScope.launch {
      featureStore.configFlow.collect { cfg ->
        val prevMode = _uiState.value.stripConfig.connectionMode
        _uiState.update { it.copy(stripConfig = cfg) }
        if (cfg.connectionMode == StripConnectionMode.DIRECT_LAN) {
          if (prevMode != StripConnectionMode.DIRECT_LAN || !DirectStripServer.state.value.isListening) {
            DirectStripServer.start()
            if (isAppForeground.value) {
              DirectStripService.start(getApplication())
            }
          }
        } else if (prevMode == StripConnectionMode.DIRECT_LAN) {
          DirectStripService.stop(getApplication())
        }
      }
    }

    viewModelScope.launch {
      DirectStripServer.state.collect { direct ->
        val stateNow = _uiState.value
        val directStatus = direct.stripStatus
        if (directStatus != null && direct.isConnected) {
          directStatus.o.forEachIndexed { idx, outlet ->
            if (outlet.w > (peakOutletWatts[idx] ?: 0f)) peakOutletWatts[idx] = outlet.w
          }
        }
        val now = System.currentTimeMillis()
        _uiState.update { state ->
          val cleanedPending =
            if (state.isDirectStripMode && directStatus != null) {
              state.pendingOutlets.filter { (idx, pending) ->
                val outlet = directStatus.o.getOrNull(idx)
                val settled = outlet != null && outlet.isOn == pending.wantOn
                !settled && (now - pending.timestampMs) < 4000L
              }
            } else {
              state.pendingOutlets
            }
          val updated =
            state.copy(
              directStripState = direct,
              pendingOutlets = cleanedPending,
            )
          updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
        }
        if (stateNow.isDirectStripMode && direct.isConnected && directStatus != null) {
          onLiveStripTelemetrySample(directStatus)
        }
      }
    }

    viewModelScope.launch {
      while (isActive) {
        delay(15_000L)
        val sNow = _uiState.value
        val activeStrip = sNow.activeStripStatus
        if (activeStrip != null && activeStrip.on) {
          val clockRes =
            automationEngine.evaluateClock(
              strip = activeStrip,
              config = sNow.stripConfig,
              outletNames = sNow.prefs.outletNames,
            )
          handleAutomationEvaluation(clockRes)
        }
        updateAutoTimerCountdowns()
      }
    }
    viewModelScope.launch {
      prefsRepo.preferencesFlow.collect { prefs ->
        val prevPrefs = _uiState.value.prefs
        val firstLoad = !_uiState.value.prefsLoaded
        val modeChanged = firstLoad || prefs.connectionMode != prevPrefs.connectionMode
        val hostChanged = prefs.espHost != prevPrefs.espHost
        val mqttCfg = prefs.toMqttConfig()
        val mqttChanged = mqttCfg != prevPrefs.toMqttConfig()

        repo.updateBaseUrl(prefs.espHost)

        // Keep MQTT connected passively even in LOCAL mode when configured so Relay 1 & 2 state stays synced in real time
        if (mqttCfg.isValid) {
          if (firstLoad || modeChanged || mqttChanged) {
            mqtt.connect(mqttCfg)
          }
        } else {
          mqtt.disconnect()
        }

        _uiState.update { state ->
          val resolved = ControlSlotResolver.resolve(state.commands, prefs.pinnedSlots)
          val conn =
            if (prefs.connectionMode == ConnectionMode.REMOTE) {
              val snap = mqtt.snapshot.value
              when {
                !mqttCfg.isValid -> ConnectionState.UNCONFIGURED
                snap.isConnecting && !snap.brokerConnected -> ConnectionState.CONNECTING
                snap.brokerConnected && snap.hubOnline -> ConnectionState.ONLINE
                else -> ConnectionState.OFFLINE
              }
            } else {
              if (prefs.espHost.isBlank()) ConnectionState.UNCONFIGURED
              else if (state.connectionState == ConnectionState.UNCONFIGURED || hostChanged || modeChanged)
                ConnectionState.CONNECTING
              else state.connectionState
            }
          val updated =
            state.copy(
              prefsLoaded = true,
              prefs = prefs,
              resolvedSlots = resolved,
              connectionState = conn,
              mqttBrokerConnected = if (prefs.connectionMode == ConnectionMode.REMOTE) mqtt.snapshot.value.brokerConnected else false,
              mqttHubOnline = if (prefs.connectionMode == ConnectionMode.REMOTE) mqtt.snapshot.value.hubOnline else false,
            )
          updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
        }

        if (prefs.connectionMode == ConnectionMode.LOCAL &&
          (hostChanged || modeChanged) &&
          prefs.espHost.isNotBlank()
        ) {
          consecutiveLocalFailures = 0
          lastStripFetchMs = 0L
          lastCommandsFetchMs = 0L
          lastDeviceFetchMs = 0L
          lastIrFetchMs = 0L
          lastClapFetchMs = 0L
          lastClapToggleMs = 0L
          logSinceCursor = 0L
          logCarryBuffer = ""
          initialLogReplayed = false
          _uiState.update { it.copy(logEntries = emptyList()) }
          refreshAllInitial()
        }

        if (firstLoad && prefs.autoSwitchMode) {
          lastNetworkKey = currentNetworkKey()
          evaluateAutoSwitchMode(force = true)
        }

        if (!autoUpdateChecked && prefs.autoCheckUpdates && prefs.updateCheckUrl.isNotBlank()) {
          autoUpdateChecked = true
          checkForUpdates(manual = false)
        }
      }
    }

    viewModelScope.launch {
      mqtt.snapshot.collect { snap ->
        val currentState = _uiState.value
        val mqttRelays = buildMap<Int, Boolean> {
          putAll(currentState.liveRelayStates)
          snap.relay1On?.let { put(1, it) }
          snap.relay2On?.let { put(2, it) }
        }

        if (currentState.prefs.connectionMode != ConnectionMode.REMOTE) {
          // Local mode: silently sync real-time Relay 1 & 2 state without touching HTTP connection state/commands
          if (mqttRelays != currentState.liveRelayStates) {
            _uiState.update { state ->
              val updated = state.copy(liveRelayStates = mqttRelays)
              updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
            }
          }
          return@collect
        }

        val mqttCfg = currentState.prefs.toMqttConfig()
        val now = System.currentTimeMillis()
        _uiState.update { state ->
          val nextCommands = if (snap.commands.isNotEmpty()) snap.commands else state.commands
          val nextStrip = snap.stripStatus ?: state.stripStatus
          nextStrip?.o?.forEachIndexed { idx, outlet ->
            if (outlet.w > (peakOutletWatts[idx] ?: 0f)) {
              peakOutletWatts[idx] = outlet.w
            }
          }
          val cleanedPending =
            if (nextStrip != null) {
              state.pendingOutlets.filter { (idx, pending) ->
                val outlet = nextStrip.o.getOrNull(idx)
                val settled = outlet != null && outlet.isOn == pending.wantOn
                !settled && (now - pending.timestampMs) < 4000L
              }
            } else {
              state.pendingOutlets
            }
          val conn =
            when {
              !mqttCfg.isValid -> ConnectionState.UNCONFIGURED
              snap.isConnecting && !snap.brokerConnected -> ConnectionState.CONNECTING
              snap.brokerConnected && snap.hubOnline -> ConnectionState.ONLINE
              else -> ConnectionState.OFFLINE
            }
          val updated =
            state.copy(
              commands = nextCommands,
              resolvedSlots = ControlSlotResolver.resolve(nextCommands, state.prefs.pinnedSlots),
              stripStatus = nextStrip,
              pendingOutlets = cleanedPending,
              connectionState = conn,
              mqttBrokerConnected = snap.brokerConnected,
              mqttHubOnline = snap.hubOnline,
              liveRelayStates = mqttRelays,
            )
          updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
        }
        if (!_uiState.value.isDirectStripMode && snap.stripStatus != null && snap.stripStatus.on) {
          onLiveStripTelemetrySample(snap.stripStatus)
        }
      }
    }

    viewModelScope.launch {
      mqtt.resultEvents.collect { res ->
        if (_uiState.value.prefs.connectionMode != ConnectionMode.REMOTE) return@collect
        if (res.endsWith(":fail")) {
          emitToast("ESP32: $res", error = true)
        }
      }
    }

    startPollingLoop()

    viewModelScope.launch {
      @OptIn(FlowPreview::class)
      _uiState
        .filter { it.prefsLoaded }
        .map { state -> buildWidgetSyncTuple(state) }
        .distinctUntilChanged()
        .debounce(250L)
        .collect { (snapshot, _) ->
          if (isAppForeground.value) {
            widgetStore.save(snapshot.copy(lastUpdatedMs = System.currentTimeMillis()))
            VoiceHubWidgetUpdater.updateAll(getApplication())
          }
        }
    }

    // Immediate OS alert when an active ESP32 Hub drops offline unexpectedly
    viewModelScope.launch {
      _uiState
        .map { it.connectionState }
        .distinctUntilChanged()
        .collect { next ->
          val prev = prevConnStateForAlert
          prevConnStateForAlert = next
          val now = System.currentTimeMillis()
          if (next == ConnectionState.ONLINE) {
            lastConnectionOnlineSinceMs = now
          } else if (
            prev == ConnectionState.ONLINE &&
            next == ConnectionState.OFFLINE &&
            _uiState.value.prefs.alertOnHubDisconnect &&
            now > suppressDisconnectAlertUntilMs &&
            lastConnectionOnlineSinceMs > 0L &&
            (now - lastConnectionOnlineSinceMs) >= 12_000L &&
            (now - lastDisconnectAlertSentMs) >= 300_000L
          ) {
            lastDisconnectAlertSentMs = now
            val sm = currentStrings().smart
            featureStore.appendAlert(sm.notifHubDisconnectedTitle, sm.notifHubDisconnectedBody, isWarning = true)
            DirectStripNotifications.postAlert(
              context = getApplication(),
              id = 51001,
              title = sm.notifHubDisconnectedTitle,
              body = sm.notifHubDisconnectedBody,
              isUrgent = true,
            )
          }
        }
    }

    // Keep Android dynamic app shortcuts synced with pinned slots & selected language
    viewModelScope.launch {
      @OptIn(FlowPreview::class)
      _uiState
        .filter { it.prefsLoaded }
        .map { Triple(it.commands, it.resolvedSlots, it.prefs.language) }
        .distinctUntilChanged()
        .debounce(400L)
        .collect { (cmds, slots, lang) ->
          val strings = if (lang == AppLanguage.ARABIC) ArabicStrings else EnglishStrings
          AppShortcutSyncManager.sync(getApplication(), strings, cmds, slots)
        }
    }
  }

  fun setAppForeground(foreground: Boolean) {
    val changed = isAppForeground.value != foreground
    isAppForeground.value = foreground
    if (!foreground) return

    consecutiveLocalFailures = 0
    val state = _uiState.value
    if (!state.prefsLoaded) return

    if (changed && state.prefs.autoSwitchMode) {
      evaluateAutoSwitchMode()
    }

    if (state.stripConfig.connectionMode == StripConnectionMode.DIRECT_LAN && changed) {
      DirectStripServer.start()
      DirectStripService.start(getApplication())
    }

    val mqttCfg = state.prefs.toMqttConfig()
    if (mqttCfg.isValid) {
      mqtt.connect(mqttCfg)
    }
    if (!state.isRemoteMode && state.prefs.espHost.isNotBlank() && changed) {
      viewModelScope.launch {
        pollStripOnce()
        loadDeviceInfo(silent = true)
        loadRelayStatus()
        loadClapStatus()
      }
    }
  }

  private fun buildWidgetSyncTuple(state: VoiceHubUiState): Pair<WidgetSnapshot, String> {
    val activeStrip = state.activeStripStatus
    val hubOnline =
      if (state.isDirectStripMode) state.directStripState.isConnected
      else state.connectionState == ConnectionState.ONLINE
    val deviceSnapshots =
      ControlDeviceKey.entries.map { dev ->
        val live = state.deviceLiveStates[dev]
        WidgetDeviceSnapshot(
          key = dev.key,
          isOn = live?.isOn,
          source = (live?.source ?: DeviceStateSource.NONE).name,
          relayNumber = live?.relayNumber,
          watts = live?.watts,
        )
      }
    val snap =
      WidgetSnapshot(
        hubOnline = hubOnline,
        commands = state.commands,
        stripStatus = activeStrip,
        relay1On = state.liveRelayStates[1],
        relay2On = state.liveRelayStates[2],
        clapOn = state.clapStatus?.isEnabled,
        devices = deviceSnapshots,
        peakOutletWatts = peakOutletWatts.mapKeys { it.key.toString() },
        lastUpdatedMs = 0L,
      )
    val prefSignature =
      "${state.prefs.themeMode}|${state.prefs.language}|${state.prefs.connectionMode}|" +
        "${state.stripConfig.connectionMode}|${state.prefs.espHost}|${state.prefs.outletNames}|" +
        "${state.prefs.pinnedSlots}|${state.prefs.hiddenCommandIds}|${state.prefs.relayMappingMode}|" +
        "${state.clapStatus?.isEnabled}|${state.prefs.energyCurrency}"
    return snap to prefSignature
  }

  private fun currentStrings() =
    if (_uiState.value.prefs.language == AppLanguage.ARABIC) ArabicStrings else EnglishStrings

  private fun emitToast(msg: String, error: Boolean = false) {
    _toastChannel.trySend(ToastEvent(msg, error))
  }

  private fun markLocalSuccess() {
    consecutiveLocalFailures = 0
  }

  private fun markLocalFailure(err: Throwable, forceCheck: Boolean = false) {
    if (err is kotlinx.coroutines.CancellationException) return
    consecutiveLocalFailures++
    val state = _uiState.value
    if (state.isRemoteMode || state.prefs.espHost.isBlank()) return
    val threshold = if (state.connectionState == ConnectionState.CONNECTING || forceCheck) 2 else 3
    if (consecutiveLocalFailures >= threshold) {
      _uiState.update { it.copy(connectionState = ConnectionState.OFFLINE) }
    }
  }

  fun selectTab(tab: AppTab) {
    if (_uiState.value.activeTab == tab) return
    _uiState.update { it.copy(activeTab = tab) }
    if (_uiState.value.isRemoteMode || _uiState.value.prefs.espHost.isBlank()) return
    tabFetchJob?.cancel()
    tabFetchJob =
      viewModelScope.launch {
        val now = System.currentTimeMillis()
        when (tab) {
          AppTab.CONTROL -> {
            if (now - lastStripFetchMs > 1_500L) pollStripOnce()
            if (_uiState.value.clapStatus == null || now - lastClapFetchMs > 1_500L) loadClapStatus()
            loadRelayStatus()
            if (_uiState.value.commands.isEmpty() || now - lastCommandsFetchMs > 8_000L) loadCommands(silent = true)
          }
          AppTab.COMMANDS -> {
            if (_uiState.value.commands.isEmpty() || now - lastCommandsFetchMs > 4_000L) loadCommands(silent = true)
            if (_uiState.value.heardOpen) loadHeard()
          }
          AppTab.STRIP -> {
            if (now - lastStripFetchMs > 1_200L) pollStripOnce()
          }
          AppTab.MAINTENANCE -> onMaintSubTabEntered(_uiState.value.activeMaintSubTab)
        }
      }
  }

  fun selectMaintSubTab(subTab: MaintSubTab) {
    _uiState.update { it.copy(activeMaintSubTab = subTab) }
    if (_uiState.value.isRemoteMode || _uiState.value.prefs.espHost.isBlank()) return
    tabFetchJob?.cancel()
    tabFetchJob = viewModelScope.launch { onMaintSubTabEntered(subTab) }
  }

  private suspend fun onMaintSubTabEntered(subTab: MaintSubTab) {
    val now = System.currentTimeMillis()
    when (subTab) {
      MaintSubTab.LOG -> pollLogOnce()
      MaintSubTab.DEVICE -> if (_uiState.value.deviceInfo == null || now - lastDeviceFetchMs > 3_000L) loadDeviceInfo(silent = true)
      MaintSubTab.IR -> {
        if (now - lastIrFetchMs > 5_000L || _uiState.value.irSignals.isEmpty()) {
          loadIrConfig()
          loadIrList()
        }
      }
      MaintSubTab.MIC -> {
        loadMicStatus()
        loadClapStatus(force = true)
      }
      MaintSubTab.BACKUP -> Unit
    }
  }

  private fun startPollingLoop() {
    pollJob?.cancel()
    pollJob =
      viewModelScope.launch {
        var tick = 0
        while (isActive) {
          val state = _uiState.value
          if (isAppForeground.value && !state.isRemoteMode && state.prefs.espHost.isNotBlank()) {
            when (state.activeTab) {
              AppTab.CONTROL -> {
                if (tick % 2 == 0) {
                  pollStripOnce()
                  loadClapStatus()
                  loadRelayStatus()
                }
              }
              AppTab.STRIP -> {
                pollStripOnce()
              }
              AppTab.COMMANDS -> {
                if (state.heardOpen) loadHeard()
              }
              AppTab.MAINTENANCE -> {
                when (state.activeMaintSubTab) {
                  MaintSubTab.LOG -> if (!state.logPaused) pollLogOnce()
                  MaintSubTab.DEVICE -> if (tick % 3 == 0) loadDeviceInfo(silent = true)
                  MaintSubTab.MIC -> {
                    loadMicStatus()
                    loadClapStatus()
                  }
                  MaintSubTab.IR, MaintSubTab.BACKUP -> Unit
                }
              }
            }
            tick++
          }
          val delayMs =
            if (!isAppForeground.value) {
              3000L
            } else if (state.activeTab == AppTab.MAINTENANCE && state.activeMaintSubTab == MaintSubTab.LOG) {
              1200L
            } else {
              maxOf(state.prefs.pollIntervalMs, 2000L)
            }
          delay(delayMs)
        }
      }
  }

  fun refreshAllInitial() {
    if (_uiState.value.isRemoteMode || _uiState.value.prefs.espHost.isBlank()) return
    viewModelScope.launch {
      loadDeviceInfo(silent = true)
      loadRelayStatus()
      loadClapStatus(force = true)
      loadCommands(silent = true)
      pollStripOnce()
      loadIrList()
      loadHeardConfig()
      loadHeard(applyToState = true)
      pollLogOnce(silentError = true)
    }
  }

  // ---- Device Info & Time Sync ----
  suspend fun loadDeviceInfo(silent: Boolean = false) {
    repo.getDeviceInfo().onSuccess { info ->
      lastDeviceFetchMs = System.currentTimeMillis()
      markLocalSuccess()
      _uiState.update { state ->
        val relayUpdates = mutableMapOf<Int, Boolean>().apply { putAll(state.liveRelayStates) }
        info.r1?.let { relayUpdates[1] = it != 0 }
        info.r2?.let { relayUpdates[2] = it != 0 }
        info.relays?.getOrNull(0)?.let { relayUpdates[1] = it != 0 }
        info.relays?.getOrNull(1)?.let { relayUpdates[2] = it != 0 }
        val updated =
          state.copy(
            deviceInfo = info,
            connectionState = ConnectionState.ONLINE,
            liveRelayStates = relayUpdates,
          )
        updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
      }
      if (info.sync == 0 && System.currentTimeMillis() - lastTimeSyncMs > 30_000L) {
        lastTimeSyncMs = System.currentTimeMillis()
        repo.syncTime(System.currentTimeMillis() / 1000L)
      }
    }.onFailure { err ->
      markLocalFailure(err, forceCheck = !silent)
    }
  }

  fun syncDeviceTimeManual() {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    viewModelScope.launch {
      repo.syncTime(System.currentTimeMillis() / 1000L)
        .onSuccess {
          emitToast("Time synced with phone")
          loadDeviceInfo()
        }
        .onFailure { emitToast("Failed to sync time", error = true) }
    }
  }

  fun rebootDevice() {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    suppressDisconnectAlertUntilMs = System.currentTimeMillis() + 25_000L
    viewModelScope.launch {
      repo.rebootDevice()
        .onSuccess { emitToast("Rebooting ESP32 hub...") }
        .onFailure { emitToast("Reboot command sent or device disconnected", error = false) }
    }
  }

  // ---- Strip Polling & Actions (ESP32 Hub & Direct LAN :10086) ----
  private suspend fun pollStripOnce() {
    if (_uiState.value.isRemoteMode) return
    repo.getStripStatus().onSuccess { strip ->
      val now = System.currentTimeMillis()
      lastStripFetchMs = now
      markLocalSuccess()
      strip.o.forEachIndexed { idx, outlet ->
        if (outlet.w > (peakOutletWatts[idx] ?: 0f)) {
          peakOutletWatts[idx] = outlet.w
        }
      }
      _uiState.update { state ->
        val cleanedPending =
          if (!state.isDirectStripMode) {
            state.pendingOutlets.filter { (idx, pending) ->
              val outlet = strip.o.getOrNull(idx)
              val settled = outlet != null && outlet.isOn == pending.wantOn
              !settled && (now - pending.timestampMs) < 4000L
            }
          } else {
            state.pendingOutlets
          }
        val updated =
          state.copy(
            stripStatus = strip,
            pendingOutlets = cleanedPending,
            connectionState = ConnectionState.ONLINE,
          )
        updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
      }
      if (!_uiState.value.isDirectStripMode && strip.on) {
        onLiveStripTelemetrySample(strip)
      }
    }.onFailure { err ->
      markLocalFailure(err)
    }
  }

  private suspend fun dispatchStripCommand(outletNumber: Int, action: String): Result<Unit> {
    val state = _uiState.value
    return when {
      state.isDirectStripMode -> DirectStripServer.sendOnoff(outletNumber, action)
      state.isRemoteMode -> mqtt.publishStrip(outletNumber, action)
      else -> repo.setStripOutlet(outletNumber, action)
    }
  }

  fun setStripOutlet(index: Int, turnOn: Boolean) {
    val state = _uiState.value
    if (index !in 0..3) return
    val strip = state.activeStripStatus
    if (state.isDirectStripMode) {
      if (!state.directStripState.isConnected || strip == null || !strip.on) {
        emitToast(currentStrings().strip.directStripNotConnected, error = true)
        return
      }
    } else {
      if (state.connectionState == ConnectionState.OFFLINE || state.connectionState == ConnectionState.UNCONFIGURED) {
        emitToast("Hub is offline", error = true)
        return
      }
      if (strip == null || !strip.on) {
        emitToast("Power strip is not connected to hub", error = true)
        return
      }
    }
    val action = if (turnOn) "on" else "off"
    viewModelScope.launch {
      dispatchStripCommand(index + 1, action)
        .onSuccess {
          _uiState.update { s ->
            s.copy(pendingOutlets = s.pendingOutlets + (index to PendingOutlet(turnOn, System.currentTimeMillis())))
          }
          if (!state.isRemoteMode && !state.isDirectStripMode) {
            delay(850)
            pollStripOnce()
          }
        }
        .onFailure { err ->
          emitToast(err.message ?: "Failed to switch outlet", error = true)
        }
    }
  }

  fun toggleStripOutlet(index: Int) {
    val state = _uiState.value
    val strip = state.activeStripStatus
    if (state.isDirectStripMode) {
      if (!state.directStripState.isConnected || strip == null || !strip.on) {
        emitToast(currentStrings().strip.directStripNotConnected, error = true)
        return
      }
    } else {
      if (state.connectionState == ConnectionState.OFFLINE || state.connectionState == ConnectionState.UNCONFIGURED) {
        emitToast("Hub is offline", error = true)
        return
      }
      if (strip == null || !strip.on) {
        emitToast("Power strip is not connected to hub", error = true)
        return
      }
    }
    val currentlyOn = strip.o.getOrNull(index)?.isOn ?: false
    setStripOutlet(index, !currentlyOn)
  }

  fun setStripAll(turnOn: Boolean) {
    val state = _uiState.value
    val strip = state.activeStripStatus
    if (state.isDirectStripMode) {
      if (!state.directStripState.isConnected || strip == null || !strip.on) {
        emitToast(currentStrings().strip.directStripNotConnected, error = true)
        return
      }
    } else if (strip == null || !strip.on) {
      emitToast("Power strip is not connected to hub", error = true)
      return
    }
    val action = if (turnOn) "on" else "off"
    viewModelScope.launch {
      dispatchStripCommand(0, action)
        .onSuccess {
          emitToast(if (turnOn) "All outlets turned ON" else "All outlets turned OFF")
          if (!state.isRemoteMode && !state.isDirectStripMode) {
            delay(850)
            pollStripOnce()
          }
        }
        .onFailure { emitToast(it.message ?: "Command failed", error = true) }
    }
  }

  fun toggleStripMasterHub() {
    val strip = _uiState.value.activeStripStatus ?: return
    if (!strip.on) return
    val anyOn = strip.o.any { it.isOn }
    setStripAll(!anyOn)
  }

  fun refreshStripManual() {
    val state = _uiState.value
    if (state.isDirectStripMode) {
      DirectStripServer.refreshLocalIp()
      viewModelScope.launch {
        DirectStripServer.requestRefreshNow()
          .onSuccess { emitToast("Refreshing direct telemetry...") }
          .onFailure { emitToast(currentStrings().strip.directStripNotConnected, error = true) }
      }
      return
    }
    if (state.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    viewModelScope.launch {
      repo.refreshStrip()
        .onSuccess {
          emitToast("Refreshing telemetry...")
          delay(700)
          pollStripOnce()
        }
        .onFailure { emitToast(it.message ?: "Power strip not connected", error = true) }
    }
  }

  fun fetchStripRaw() {
    val state = _uiState.value
    if (state.isDirectStripMode) {
      val formatted = MttlProtocolParser.formatRawDiagnostic(state.directStripState.rawFrame)
      _uiState.update { it.copy(stripRawDiagnostic = formatted) }
      return
    }
    if (state.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    viewModelScope.launch {
      repo.getStripRaw()
        .onSuccess { raw ->
          _uiState.update { it.copy(stripRawDiagnostic = MttlProtocolParser.formatRawDiagnostic(raw)) }
        }
        .onFailure { emitToast("Hub unreachable", error = true) }
    }
  }

  private suspend fun executeCommandById(cmdId: Int): Result<Unit> =
    if (_uiState.value.isRemoteMode) mqtt.publishRun(cmdId)
    else repo.runCommand(cmdId)

  // ---- Control Tab: Relays, PC, Everything OFF, Say ----
  fun pressControlDevice(device: ControlDeviceKey) {
    val state = _uiState.value
    val resolved = state.resolvedSlots
    val onId = resolved[device.onSlot]
    val offId = resolved[device.offSlot]
    val live = state.deviceLiveStates[device]
    val relayNum = live?.relayNumber
    val currentlyOn = live?.isOn ?: (state.prefs.trackedDeviceStates[device.key] == true)
    val nextOn = !currentlyOn

    if (onId == null) {
      // If this is a Relay-backed switch (Remote MQTT or Local /api/relay), toggle hardware relay directly!
      if (relayNum != null) {
        viewModelScope.launch {
          _uiState.update { it.copy(busyDevices = it.busyDevices + device.key) }
          if (state.isRemoteMode) {
            val res = mqtt.publishRelay(relayNum, if (nextOn) "on" else "off")
            _uiState.update { it.copy(busyDevices = it.busyDevices - device.key) }
            res.onSuccess {
              lastAppDeviceTriggerMs[device] = System.currentTimeMillis()
              prefsRepo.setTrackedDeviceState(device.key, nextOn)
            }.onFailure {
              emitToast("Execution failed or hub unreachable", error = true)
            }
          } else {
            val res = repo.setRelay(relayNum, if (nextOn) "on" else "off")
            _uiState.update { it.copy(busyDevices = it.busyDevices - device.key) }
            res.onSuccess { relays ->
              lastAppDeviceTriggerMs[device] = System.currentTimeMillis()
              markLocalSuccess()
              val rState = if (relayNum == 1) relays.r1 != 0 else relays.r2 != 0
              prefsRepo.setTrackedDeviceState(device.key, rState)
              _uiState.update { s ->
                val updated =
                  s.copy(
                    liveRelayStates = s.liveRelayStates + (1 to (relays.r1 != 0)) + (2 to (relays.r2 != 0)),
                    connectionState = ConnectionState.ONLINE,
                  )
                updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
              }
            }.onFailure {
              emitToast("Execution failed or hub unreachable", error = true)
            }
          }
        }
        return
      }
      emitToast("Bind a command first: Edit -> Tap command -> Pin", error = true)
      return
    }

    val isExplicitDual = offId != null
    val targetCmdId = if (isExplicitDual) (if (nextOn) onId else offId!!) else onId

    viewModelScope.launch {
      _uiState.update { it.copy(busyDevices = it.busyDevices + device.key) }
      lastAppDeviceTriggerMs[device] = System.currentTimeMillis()
      val result = executeCommandById(targetCmdId)
      _uiState.update { it.copy(busyDevices = it.busyDevices - device.key) }

      result.onSuccess {
        val isTracked = isExplicitDual || device == ControlDeviceKey.TV || device == ControlDeviceKey.AC || relayNum != null
        if (isTracked) {
          logInferredDeviceStates[device] = nextOn
          if (deviceStateSources[device] != DeviceStateSource.STRIP && relayNum == null) {
            deviceStateSources[device] = DeviceStateSource.MANUAL
          }
          prefsRepo.setTrackedDeviceState(device.key, nextOn)
          if (relayNum != null && !state.isRemoteMode && !mqtt.snapshot.value.brokerConnected) {
            _uiState.update { s ->
              val updated = s.copy(liveRelayStates = s.liveRelayStates + (relayNum to nextOn))
              updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
            }
          }
        } else {
          _uiState.update { it.copy(flashedDevices = it.flashedDevices + device.key) }
          delay(900)
          _uiState.update { it.copy(flashedDevices = it.flashedDevices - device.key) }
        }
      }.onFailure {
        emitToast("Execution failed or hub unreachable", error = true)
      }
    }
  }

  fun toggleRelays1And2() {
    val state = _uiState.value
    if (state.isTogglingRelays) return
    val relayDevices = listOf(ControlDeviceKey.CEIL, ControlDeviceKey.RING)
    val relayMap =
      DeviceStateInference.resolveRelayMapping(
        mode = state.prefs.relayMappingMode,
        commands = state.commands,
        resolvedSlots = state.resolvedSlots,
        cachedRelays = state.prefs.detectedDeviceRelays,
      )

    viewModelScope.launch {
      _uiState.update {
        it.copy(
          isTogglingRelays = true,
          busyDevices = it.busyDevices + relayDevices.map { d -> d.key },
        )
      }
      val now = System.currentTimeMillis()
      relayDevices.forEach { lastAppDeviceTriggerMs[it] = now }

      var anySucceeded = false
      var anyAttempted = false

      try {
        if (state.isRemoteMode) {
          anyAttempted = true
          val r1Res = mqtt.publishRelay(1, "toggle")
          delay(80L)
          val r2Res = mqtt.publishRelay(2, "toggle")
          if (r1Res.isSuccess || r2Res.isSuccess) {
            anySucceeded = true
            relayDevices.forEach { dev ->
              val cur =
                state.deviceLiveStates[dev]?.isOn
                  ?: (state.prefs.trackedDeviceStates[dev.key] == true)
              val nextOn = !cur
              logInferredDeviceStates[dev] = nextOn
              prefsRepo.setTrackedDeviceState(dev.key, nextOn)
            }
          }
        } else {
          val resolved = state.resolvedSlots
          val hasBoundCommands =
            relayDevices.any { resolved[it.onSlot] != null }
          val mqttReady = mqtt.snapshot.value.brokerConnected

          if (hasBoundCommands) {
            for ((index, dev) in relayDevices.withIndex()) {
              val onId = resolved[dev.onSlot]
              val offId = resolved[dev.offSlot]
              val relayNum = relayMap[dev] ?: if (dev == ControlDeviceKey.CEIL) 1 else 2
              val curOn =
                state.deviceLiveStates[dev]?.isOn
                  ?: state.liveRelayStates[relayNum]
                  ?: (state.prefs.trackedDeviceStates[dev.key] == true)
              val nextOn = !curOn

              if (onId != null) {
                anyAttempted = true
                val targetCmdId = if (offId != null) (if (nextOn) onId else offId) else onId
                val res = repo.runCommand(targetCmdId)
                if (res.isSuccess) {
                  anySucceeded = true
                  logInferredDeviceStates[dev] = nextOn
                  prefsRepo.setTrackedDeviceState(dev.key, nextOn)
                  if (!mqttReady) {
                    _uiState.update { s ->
                      val updated = s.copy(liveRelayStates = s.liveRelayStates + (relayNum to nextOn))
                      updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
                    }
                  }
                }
                if (index == 0) delay(150L)
              } else {
                anyAttempted = true
                val res = repo.setRelay(relayNum, "toggle")
                if (res.isSuccess) {
                  anySucceeded = true
                  val relays = res.getOrNull()
                  if (relays != null) {
                    val actual = if (relayNum == 1) relays.r1 != 0 else relays.r2 != 0
                    logInferredDeviceStates[dev] = actual
                    prefsRepo.setTrackedDeviceState(dev.key, actual)
                    _uiState.update { s ->
                      val updated =
                        s.copy(
                          liveRelayStates = s.liveRelayStates + (1 to (relays.r1 != 0)) + (2 to (relays.r2 != 0)),
                          connectionState = ConnectionState.ONLINE,
                        )
                      updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
                    }
                  }
                } else if (mqttReady && mqtt.publishRelay(relayNum, "toggle").isSuccess) {
                  anySucceeded = true
                }
              }
            }
          } else {
            anyAttempted = true
            val r1Res = repo.setRelay(1, "toggle")
            delay(80L)
            val r2Res = repo.setRelay(2, "toggle")
            if (r1Res.isSuccess || r2Res.isSuccess) {
              anySucceeded = true
              val latest = r2Res.getOrNull() ?: r1Res.getOrNull()
              if (latest != null) {
                _uiState.update { s ->
                  val updated =
                    s.copy(
                      liveRelayStates = s.liveRelayStates + (1 to (latest.r1 != 0)) + (2 to (latest.r2 != 0)),
                      connectionState = ConnectionState.ONLINE,
                    )
                  updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
                }
              }
            } else if (mqttReady) {
              val m1 = mqtt.publishRelay(1, "toggle")
              delay(80L)
              val m2 = mqtt.publishRelay(2, "toggle")
              anySucceeded = m1.isSuccess || m2.isSuccess
            }
          }
        }
      } finally {
        _uiState.update {
          it.copy(
            isTogglingRelays = false,
            busyDevices = it.busyDevices - relayDevices.map { d -> d.key }.toSet(),
          )
        }
      }

      if (!anyAttempted) {
        emitToast("Bind Ceiling/Ring commands first or connect MQTT", error = true)
      } else if (!anySucceeded) {
        emitToast("Execution failed or hub unreachable", error = true)
      }
    }
  }

  fun flipTrackedDeviceState(device: ControlDeviceKey) {
    val state = _uiState.value
    val live = state.deviceLiveStates[device]
    val currentlyOn = live?.isOn ?: (state.prefs.trackedDeviceStates[device.key] == true)
    val next = !currentlyOn
    viewModelScope.launch {
      logInferredDeviceStates[device] = next
      deviceStateSources[device] = DeviceStateSource.MANUAL
      prefsRepo.setTrackedDeviceState(device.key, next)
      if (live?.relayNumber != null) {
        _uiState.update { s ->
          val updated = s.copy(liveRelayStates = s.liveRelayStates + (live.relayNumber to next))
          updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
        }
      }
      emitToast("${device.title} state set to ${if (next) "ON" else "OFF"}")
    }
  }

  fun triggerPcSlot(slot: ControlSlot) {
    val id = _uiState.value.resolvedSlots[slot]
    if (id == null) {
      emitToast("Bind a command first: Edit -> Tap command -> Pin", error = true)
      return
    }
    viewModelScope.launch {
      executeCommandById(id)
        .onSuccess {
          _uiState.update { it.copy(flashedPcSlot = slot) }
          delay(800)
          _uiState.update { it.copy(flashedPcSlot = null) }
        }
        .onFailure { emitToast("Execution failed", error = true) }
    }
  }

  fun executeEverythingOff() {
    val state = _uiState.value
    if (state.connectionState == ConnectionState.OFFLINE || state.connectionState == ConnectionState.UNCONFIGURED) {
      emitToast("Hub is offline", error = true)
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isKillingAll = true) }
      val r = state.resolvedSlots
      val done = mutableListOf<String>()
      val skipped = mutableListOf<String>()

      suspend fun turnOffDevice(dev: ControlDeviceKey) {
        val offId = r[dev.offSlot]
        val onId = r[dev.onSlot]
        val live = _uiState.value.deviceLiveStates[dev]
        val wasOn = live?.isOn ?: (_uiState.value.prefs.trackedDeviceStates[dev.key] == true)
        when {
          offId != null -> {
            lastAppDeviceTriggerMs[dev] = System.currentTimeMillis()
            if (executeCommandById(offId).isSuccess) {
              logInferredDeviceStates[dev] = false
              prefsRepo.setTrackedDeviceState(dev.key, false)
              done += dev.title
              delay(350)
            } else {
              skipped += dev.title
            }
          }
          onId != null && wasOn -> {
            lastAppDeviceTriggerMs[dev] = System.currentTimeMillis()
            if (executeCommandById(onId).isSuccess) {
              logInferredDeviceStates[dev] = false
              prefsRepo.setTrackedDeviceState(dev.key, false)
              done += dev.title
              delay(350)
            } else {
              skipped += dev.title
            }
          }
          onId == null -> skipped += "${dev.title} (unbound)"
        }
      }

      turnOffDevice(ControlDeviceKey.TV)
      turnOffDevice(ControlDeviceKey.AC)

      val pcId = r[ControlSlot.PC_OFF] ?: r[ControlSlot.PC_SLEEP]
      if (pcId == null) {
        skipped += "PC (unbound)"
      } else if (executeCommandById(pcId).isSuccess) {
        done += "PC"
        delay(350)
      } else {
        skipped += "PC"
      }

      val strip = _uiState.value.activeStripStatus
      val excludedHubIdx = DeviceStateInference.resolveProtectedHubOutletIndex(_uiState.value.stripConfig)
      val stripOffOk =
        if (strip == null || !strip.on) {
          skipped += "Power Strip (offline)"
          false
        } else if (excludedHubIdx !in 0..3) {
          val rStrip = dispatchStripCommand(0, "off")
          if (rStrip.isSuccess) {
            done += "Power Strip"
            delay(350)
            true
          } else {
            skipped += "Power Strip"
            false
          }
        } else {
          var anyOutletOk = false
          var allOutletsOk = true
          for (idx in 0..3) {
            if (idx == excludedHubIdx) continue
            val rOutlet = dispatchStripCommand(idx + 1, "off")
            if (rOutlet.isSuccess) {
              anyOutletOk = true
              _uiState.update { sNow ->
                sNow.copy(
                  pendingOutlets =
                    sNow.pendingOutlets + (idx to PendingOutlet(false, System.currentTimeMillis())),
                )
              }
            } else {
              allOutletsOk = false
            }
            delay(140)
          }
          if (anyOutletOk) {
            done += "Power Strip (kept #${excludedHubIdx + 1})"
          }
          if (!allOutletsOk) {
            skipped += "Power Strip"
          }
          anyOutletOk
        }

      turnOffDevice(ControlDeviceKey.CEIL)
      turnOffDevice(ControlDeviceKey.RING)

      _uiState.update { it.copy(isKillingAll = false) }
      if (!state.isRemoteMode && !state.isDirectStripMode && stripOffOk) {
        delay(900)
        pollStripOnce()
      }

      val msg =
        if (skipped.isEmpty()) "Everything turned OFF"
        else "OFF: ${done.joinToString(", ")} — Skipped: ${skipped.joinToString(", ")}"
      emitToast(msg, error = skipped.isNotEmpty())
    }
  }

  fun sendAssistantPhrase(phrase: String) {
    val trimmed = phrase.trim()
    if (trimmed.isEmpty()) return
    val isRemote = _uiState.value.isRemoteMode
    viewModelScope.launch {
      val res = if (isRemote) mqtt.publishSay(trimmed) else repo.sendSay(trimmed)
      res
        .onSuccess {
          emitToast("Sent to assistant")
          applyPhraseOrCommandMatchFromText(trimmed)
        }
        .onFailure { emitToast("Failed to send phrase", error = true) }
    }
  }

  // ---- Commands CRUD & Organization ----
  suspend fun loadCommands(silent: Boolean = false) {
    repo.getCommands().onSuccess { list ->
      lastCommandsFetchMs = System.currentTimeMillis()
      markLocalSuccess()
      val stateNow = _uiState.value
      val resolved = ControlSlotResolver.resolve(list, stateNow.prefs.pinnedSlots)

      // Persist auto-detected relay mapping from command steps so Remote mode also knows R1 vs R2
      val autoMap =
        DeviceStateInference.resolveRelayMapping(
          RelayMappingMode.AUTO,
          list,
          resolved,
          emptyMap(),
        )
      val detectedStringMap = buildMap {
        autoMap[ControlDeviceKey.CEIL]?.let { put(ControlDeviceKey.CEIL.key, it) }
        autoMap[ControlDeviceKey.RING]?.let { put(ControlDeviceKey.RING.key, it) }
      }
      if (detectedStringMap != stateNow.prefs.detectedDeviceRelays) {
        prefsRepo.setDetectedDeviceRelays(detectedStringMap)
      }

      _uiState.update { state ->
        val nextResolved = ControlSlotResolver.resolve(list, state.prefs.pinnedSlots)
        val updated =
          state.copy(
            commands = list,
            resolvedSlots = nextResolved,
            connectionState = ConnectionState.ONLINE,
          )
        updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
      }

      // Replay already-loaded log lines against newly fetched command definitions
      if (_uiState.value.logEntries.isNotEmpty()) {
        processLogLinesForDeviceStates(
          lines = _uiState.value.logEntries.map { it.message },
          isInitialReplay = true,
        )
      }
    }.onFailure { err ->
      markLocalFailure(err)
      if (!silent && err !is kotlinx.coroutines.CancellationException && _uiState.value.activeTab == AppTab.COMMANDS) {
        emitToast("Could not load commands", error = true)
      }
    }
  }

  fun setCommandSearchQuery(q: String) {
    _uiState.update { it.copy(commandSearchQuery = q) }
  }

  fun saveCommand(
    editId: Int,
    name: String,
    category: String,
    phrasesText: String,
    steps: List<CommandStep>,
    onSaved: () -> Unit = {},
  ) {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    val cleanName = name.trim()
    val cleanCat = category.trim().ifEmpty { "General" }
    var phrases =
      phrasesText
        .split('\n')
        .map { it.trim().lowercase(Locale.getDefault()) }
        .filter { it.isNotEmpty() }
    if (phrases.isEmpty() && cleanName.isNotEmpty()) {
      phrases = listOf(cleanName.lowercase(Locale.getDefault()))
    }
    val validSteps = steps.filter { it.`val`.trim().isNotEmpty() }.map { it.copy(`val` = it.`val`.trim()) }
    if (cleanName.isEmpty() || phrases.isEmpty() || validSteps.isEmpty()) {
      emitToast("Please fill command name, phrases, and at least one step", error = true)
      return
    }
    viewModelScope.launch {
      repo.saveCommand(
        SaveCommandRequest(
          id = editId,
          name = cleanName,
          cat = cleanCat,
          phrases = phrases,
          steps = validSteps,
        ),
      ).onSuccess {
        emitToast(if (editId > 0) "Command updated" else "Command saved")
        loadCommands()
        onSaved()
      }.onFailure {
        emitToast("Save failed (storage full or offline)", error = true)
      }
    }
  }

  fun runCommand(id: Int, name: String) {
    val cmd = _uiState.value.commands.firstOrNull { it.id == id }
    viewModelScope.launch {
      executeCommandById(id)
        .onSuccess {
          emitToast("Executed: $name")
          if (cmd != null) applyCommandEffectsFromApp(cmd)
        }
        .onFailure { emitToast("Failed: $name", error = true) }
    }
  }

  fun deleteCommand(id: Int, name: String) {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    viewModelScope.launch {
      repo.deleteCommand(id)
        .onSuccess {
          emitToast("Deleted: $name")
          loadCommands()
        }
        .onFailure { emitToast("Delete failed", error = true) }
    }
  }

  fun clearAllCommands() {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    viewModelScope.launch {
      repo.clearCommands()
        .onSuccess {
          emitToast("All commands cleared")
          loadCommands()
        }
        .onFailure { emitToast("Failed to clear commands", error = true) }
    }
  }

  fun toggleCategoryOpen(category: String) {
    viewModelScope.launch {
      val current = _uiState.value.prefs.openCategories.toMutableSet()
      if (!current.add(category)) current.remove(category)
      prefsRepo.setOpenCategories(current)
    }
  }

  fun setAllCategoriesOpen(open: Boolean, allCategories: List<String>) {
    viewModelScope.launch {
      prefsRepo.setOpenCategories(if (open) allCategories.toSet() else emptySet())
    }
  }

  fun moveCategory(orderedCategories: List<String>, index: Int, delta: Int) {
    val target = index + delta
    if (target !in orderedCategories.indices) return
    val mutable = orderedCategories.toMutableList()
    val item = mutable.removeAt(index)
    mutable.add(target, item)
    viewModelScope.launch { prefsRepo.setCategoryOrder(mutable) }
  }

  fun pinCommandToSlot(slot: ControlSlot, commandId: Int) {
    viewModelScope.launch { prefsRepo.pinCommandToSlot(slot, commandId) }
  }

  fun unpinSlot(slot: ControlSlot) {
    viewModelScope.launch { prefsRepo.unpinSlot(slot) }
  }

  fun toggleHideCommand(commandId: Int) {
    viewModelScope.launch { prefsRepo.toggleHiddenCommand(commandId) }
  }

  // ---- Heard Log ----
  fun toggleHeardOpen() {
    val next = !_uiState.value.heardOpen
    _uiState.update { it.copy(heardOpen = next) }
    if (next) {
      viewModelScope.launch {
        loadHeardConfig()
        loadHeard()
      }
    }
  }

  suspend fun loadHeardConfig() {
    repo.getHeardEnabled().onSuccess { enabled ->
      _uiState.update { it.copy(heardEnabled = enabled) }
    }
  }

  suspend fun loadHeard(applyToState: Boolean = false) {
    repo.getHeard().onSuccess { list ->
      _uiState.update { it.copy(heardEntries = list) }
      if (applyToState && list.isNotEmpty()) {
        // Heard log is newest-first or chronological; apply any matched voice phrases for TV/AC fallback
        val okEntries = list.filter { it.ok }
        for (entry in okEntries.reversed()) {
          applyPhraseOrCommandMatchFromText(entry.t, explicitOnly = true, fromLog = true)
        }
      }
    }
  }

  fun refreshHeardManual() {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    viewModelScope.launch { loadHeard() }
  }

  fun setHeardEnabled(enabled: Boolean) {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    viewModelScope.launch {
      repo.setHeardEnabled(enabled)
        .onSuccess {
          _uiState.update { it.copy(heardEnabled = enabled) }
          emitToast(if (enabled) "Voice capture logging enabled" else "Voice capture logging paused")
          loadHeard()
        }
        .onFailure { emitToast("Hub unreachable", error = true) }
    }
  }

  fun clearHeard() {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    viewModelScope.launch {
      repo.clearHeard()
        .onSuccess {
          emitToast("Heard log cleared")
          loadHeard()
        }
        .onFailure { emitToast("Hub unreachable", error = true) }
    }
  }

  // ---- Power Strip Names ----
  fun renameOutlet(index: Int, name: String) {
    viewModelScope.launch {
      prefsRepo.setOutletName(index, name)
      emitToast("Outlet ${index + 1} updated")
    }
  }

  // ---- IR Remote ----
  suspend fun loadIrConfig() {
    repo.getIrConfig().onSuccess { cfg ->
      _uiState.update { it.copy(irPins = cfg) }
    }
  }

  fun saveIrConfig(tx: Int, rx: Int) {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    if (tx == rx) {
      emitToast("TX and RX pins must be different", error = true)
      return
    }
    viewModelScope.launch {
      repo.saveIrConfig(tx, rx)
        .onSuccess {
          _uiState.update { it.copy(irPins = IrPinConfig(tx, rx)) }
          emitToast("IR GPIO pins saved")
        }
        .onFailure { emitToast("Failed to save IR pins", error = true) }
    }
  }

  suspend fun loadIrList() {
    repo.getIrList().onSuccess { list ->
      lastIrFetchMs = System.currentTimeMillis()
      markLocalSuccess()
      _uiState.update { it.copy(irSignals = list) }
    }
  }

  fun startIrLearn() {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    viewModelScope.launch {
      repo.startIrLearn().onSuccess {
        irLearnDeadlineMs = System.currentTimeMillis() + 15_000L
        _uiState.update {
          it.copy(
            irLearnStatus = IrLearnStatus(state = "waiting", len = 0),
            irLearnSecondsLeft = 15,
          )
        }
        irLearnPollJob?.cancel()
        irLearnPollJob =
          viewModelScope.launch {
            while (isActive) {
              delay(500)
              val res = repo.getIrLearnStatus().getOrNull() ?: continue
              val secs = ((irLearnDeadlineMs - System.currentTimeMillis()) / 1000.0)
                .let { kotlin.math.ceil(it).toInt().coerceAtLeast(0) }
              _uiState.update { it.copy(irLearnStatus = res, irLearnSecondsLeft = secs) }
              if (res.state != "waiting") break
            }
          }
      }.onFailure {
        emitToast("Hub unreachable", error = true)
      }
    }
  }

  fun testPendingIr(khz: Int, rep: Int) {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    viewModelScope.launch {
      repo.sendPendingIr(khz, rep)
        .onSuccess { emitToast("Test IR signal sent") }
        .onFailure { emitToast("Failed to send test signal", error = true) }
    }
  }

  fun saveCapturedIr(name: String, khz: Int, rep: Int, onSaved: () -> Unit = {}) {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    val clean = name.trim()
    if (clean.isEmpty()) {
      emitToast("Enter a signal name", error = true)
      return
    }
    viewModelScope.launch {
      repo.saveIrSignal(0, clean, khz, rep)
        .onSuccess {
          _uiState.update { it.copy(irLearnStatus = IrLearnStatus(state = "idle", len = 0)) }
          emitToast("IR signal saved")
          loadIrList()
          onSaved()
        }
        .onFailure { emitToast("Failed to save IR signal", error = true) }
    }
  }

  fun renameIrSignal(signal: IrSignal, newName: String) {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    val clean = newName.trim()
    if (clean.isEmpty()) return
    viewModelScope.launch {
      repo.saveIrSignal(signal.id, clean, signal.khz, signal.rep)
        .onSuccess {
          emitToast("Signal renamed")
          loadIrList()
        }
        .onFailure { emitToast("Rename failed", error = true) }
    }
  }

  fun sendIrSignal(id: Int) {
    val isRemote = _uiState.value.isRemoteMode
    val sigName = _uiState.value.irSignals.firstOrNull { it.id == id }?.name
    viewModelScope.launch {
      val res = if (isRemote) mqtt.publishIr(id) else repo.sendIrById(id)
      res
        .onSuccess {
          emitToast("IR signal sent")
          if (!sigName.isNullOrBlank()) {
            applyPhraseOrCommandMatchFromText(sigName, explicitOnly = false, fromLog = false)
          }
        }
        .onFailure { emitToast("IR send failed", error = true) }
    }
  }

  fun deleteIrSignal(signal: IrSignal) {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    viewModelScope.launch {
      repo.deleteIrSignal(signal.id)
        .onSuccess {
          emitToast("Deleted: ${signal.name}")
          loadIrList()
        }
        .onFailure { emitToast("Delete failed", error = true) }
    }
  }

  // ---- Mic & Clap Control & Direct Relay Sync ----
  suspend fun loadRelayStatus() {
    val state = _uiState.value
    if (state.isRemoteMode || state.prefs.espHost.isBlank()) return
    repo.getRelayStatus().onSuccess { relays ->
      markLocalSuccess()
      _uiState.update { s ->
        val updates = s.liveRelayStates.toMutableMap()
        updates[1] = relays.r1 != 0
        updates[2] = relays.r2 != 0
        if (updates == s.liveRelayStates) {
          if (s.connectionState != ConnectionState.ONLINE) s.copy(connectionState = ConnectionState.ONLINE) else s
        } else {
          val updated = s.copy(liveRelayStates = updates, connectionState = ConnectionState.ONLINE)
          updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
        }
      }
    }
  }

  suspend fun loadMicStatus() {
    repo.getMicStatus().onSuccess { mic ->
      markLocalSuccess()
      _uiState.update { it.copy(micStatus = mic, connectionState = ConnectionState.ONLINE) }
    }
  }

  fun saveMicConfig(gain: Int, threshold: Int) {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    viewModelScope.launch {
      repo.saveMicConfig(gain, threshold)
        .onSuccess {
          emitToast("Microphone settings saved")
          loadMicStatus()
        }
        .onFailure { emitToast("Invalid value or hub offline", error = true) }
    }
  }

  suspend fun loadClapStatus(force: Boolean = false) {
    val state = _uiState.value
    if (state.isRemoteMode || state.prefs.espHost.isBlank()) return
    val now = System.currentTimeMillis()
    if (!force && now - lastClapToggleMs <= 3_000L) return
    repo.getClapStatus().onSuccess { clap ->
      lastClapFetchMs = System.currentTimeMillis()
      markLocalSuccess()
      if (force || System.currentTimeMillis() - lastClapToggleMs > 3_000L) {
        _uiState.update { it.copy(clapStatus = clap, connectionState = ConnectionState.ONLINE) }
      }
    }
  }

  fun toggleClapControl() {
    val state = _uiState.value
    if (state.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    if (state.connectionState == ConnectionState.OFFLINE || state.connectionState == ConnectionState.UNCONFIGURED) {
      emitToast("Hub is offline", error = true)
      return
    }
    val current = state.clapStatus ?: return
    if (state.isTogglingClap) return
    val want = !current.isEnabled
    lastClapToggleMs = System.currentTimeMillis()
    _uiState.update {
      it.copy(
        clapStatus = current.copy(on = if (want) 1 else 0),
        isTogglingClap = true,
      )
    }
    viewModelScope.launch {
      repo.setClapEnabled(want)
        .onSuccess {
          _uiState.update { it.copy(isTogglingClap = false) }
          val v63 = currentStrings().v63
          emitToast(if (want) v63.clapTurnedOnToast else v63.clapTurnedOffToast)
        }
        .onFailure {
          lastClapToggleMs = 0L
          _uiState.update {
            it.copy(
              clapStatus = current,
              isTogglingClap = false,
            )
          }
          emitToast("Hub unreachable", error = true)
        }
    }
  }

  fun saveClapConfig(
    enabled: Boolean,
    minPeak: Int,
    maxPeak: Int,
    doubleAction: Int,
    tripleAction: Int,
  ) {
    val state = _uiState.value
    if (state.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    val clampedPeak = minPeak.coerceIn(200, 20000)
    val clampedMaxPeak = maxPeak.coerceIn(400, 32768)
    val m2 = doubleAction.coerceIn(0, 2)
    val m3 = tripleAction.coerceIn(0, 2)
    lastClapToggleMs = System.currentTimeMillis()
    viewModelScope.launch {
      repo.saveClapConfig(enabled, clampedPeak, clampedMaxPeak, m2, m3)
        .onSuccess {
          emitToast(currentStrings().v63.clapSavedToast)
          loadClapStatus(force = true)
        }
        .onFailure {
          lastClapToggleMs = 0L
          emitToast(currentStrings().v63.clapInvalidToast, error = true)
        }
    }
  }

  // ---- Serial Monitor & Smart Log State Inference ----
  private suspend fun pollLogOnce(silentError: Boolean = false) {
    repo.getSerialLog(logSinceCursor).onSuccess { chunk ->
      markLocalSuccess()
      val isInitialReplay = !initialLogReplayed
      initialLogReplayed = true
      val rebooted = chunk.nextSince < logSinceCursor
      logSinceCursor = chunk.nextSince
      val newLines = mutableListOf<LogEntry>()
      if (rebooted) {
        logCarryBuffer = ""
        newLines += createLogEntry("— ESP32 device rebooted —", LogLevel.SYS)
      }
      if (chunk.text.isNotEmpty()) {
        val combined = logCarryBuffer + chunk.text
        val parts = combined.split('\n')
        logCarryBuffer = parts.last()
        parts.dropLast(1).forEach { raw ->
          val clean = raw.replace("\r", "")
          if (clean.isNotBlank()) newLines += createLogEntry(clean)
        }
      }
      if (newLines.isNotEmpty()) {
        processLogLinesForDeviceStates(
          lines = newLines.map { it.message },
          isInitialReplay = isInitialReplay,
        )
      }
      _uiState.update { state ->
        val updated =
          if (newLines.isEmpty()) state.logEntries
          else (state.logEntries + newLines).takeLast(1000)
        state.copy(logEntries = updated, connectionState = ConnectionState.ONLINE)
      }
    }.onFailure { err ->
      if (!silentError) {
        markLocalFailure(err)
      }
    }
  }

  private fun computeDeviceLiveStates(state: VoiceHubUiState): Map<ControlDeviceKey, DeviceLiveState> {
    val relayMap =
      DeviceStateInference.resolveRelayMapping(
        mode = state.prefs.relayMappingMode,
        commands = state.commands,
        resolvedSlots = state.resolvedSlots,
        cachedRelays = state.prefs.detectedDeviceRelays,
      )
    val stripMap =
      DeviceStateInference.inferStripDeviceStates(
        commands = state.commands,
        resolvedSlots = state.resolvedSlots,
        outletNames = state.prefs.outletNames,
        stripStatus = state.activeStripStatus,
        peakOutletWatts = peakOutletWatts,
      )

    return ControlDeviceKey.entries.associateWith { dev ->
      when (dev) {
        ControlDeviceKey.CEIL, ControlDeviceKey.RING -> {
          val relayNum = relayMap[dev]
          val hwOn = relayNum?.let { state.liveRelayStates[it] }
          when {
            hwOn != null ->
              DeviceLiveState(
                isOn = hwOn,
                source = DeviceStateSource.RELAY,
                relayNumber = relayNum,
              )
            logInferredDeviceStates.containsKey(dev) ->
              DeviceLiveState(
                isOn = logInferredDeviceStates[dev],
                source = deviceStateSources[dev] ?: DeviceStateSource.LOG,
                relayNumber = relayNum,
              )
            state.prefs.trackedDeviceStates.containsKey(dev.key) ->
              DeviceLiveState(
                isOn = state.prefs.trackedDeviceStates[dev.key],
                source = deviceStateSources[dev] ?: DeviceStateSource.MANUAL,
                relayNumber = relayNum,
              )
            else ->
              DeviceLiveState(
                isOn = null,
                source = DeviceStateSource.NONE,
                relayNumber = relayNum,
              )
          }
        }
        ControlDeviceKey.TV, ControlDeviceKey.AC -> {
          val stripInfo = stripMap[dev]
          when {
            stripInfo?.isOn != null ->
              DeviceLiveState(
                isOn = stripInfo.isOn,
                source = DeviceStateSource.STRIP,
                watts = stripInfo.watts,
              )
            logInferredDeviceStates.containsKey(dev) ->
              DeviceLiveState(
                isOn = logInferredDeviceStates[dev],
                source = deviceStateSources[dev] ?: DeviceStateSource.LOG,
              )
            state.prefs.trackedDeviceStates.containsKey(dev.key) ->
              DeviceLiveState(
                isOn = state.prefs.trackedDeviceStates[dev.key],
                source = deviceStateSources[dev] ?: DeviceStateSource.MANUAL,
              )
            else -> DeviceLiveState(isOn = null, source = DeviceStateSource.NONE)
          }
        }
      }
    }
  }

  private suspend fun processLogLinesForDeviceStates(
    lines: List<String>,
    isInitialReplay: Boolean,
  ) {
    val state = _uiState.value
    val relayMap =
      DeviceStateInference.resolveRelayMapping(
        mode = state.prefs.relayMappingMode,
        commands = state.commands,
        resolvedSlots = state.resolvedSlots,
        cachedRelays = state.prefs.detectedDeviceRelays,
      )
    val now = System.currentTimeMillis()
    val workingRelayStates = state.liveRelayStates.toMutableMap()
    val workingDeviceStates = mutableMapOf<ControlDeviceKey, Boolean>().apply {
      ControlDeviceKey.entries.forEach { d ->
        (logInferredDeviceStates[d] ?: state.prefs.trackedDeviceStates[d.key])?.let { put(d, it) }
      }
    }
    var changedRelays = false
    val changedDevices = mutableMapOf<ControlDeviceKey, Boolean>()

    for (line in lines) {
      val res =
        DeviceStateInference.parseLogLine(
          line = line,
          commands = state.commands,
          resolvedSlots = state.resolvedSlots,
          irSignals = state.irSignals,
          relayMapping = relayMap,
        )
      res.relayUpdates.forEach { (rNum, isOn) ->
        if (workingRelayStates[rNum] != isOn) {
          workingRelayStates[rNum] = isOn
          changedRelays = true
        }
      }
      res.deviceUpdates.forEach { (dev, effect) ->
        val nextOn =
          when (effect) {
            is StateActionEffect.Explicit -> effect.isOn
            StateActionEffect.Toggle -> {
              val isRecentEcho = !isInitialReplay && (now - (lastAppDeviceTriggerMs[dev] ?: 0L)) < 4_500L
              if (isRecentEcho) null else !(workingDeviceStates[dev] ?: false)
            }
          }
        if (nextOn != null) {
          workingDeviceStates[dev] = nextOn
          logInferredDeviceStates[dev] = nextOn
          deviceStateSources[dev] = DeviceStateSource.LOG
          changedDevices[dev] = nextOn
        }
      }
    }

    if (changedRelays || changedDevices.isNotEmpty()) {
      changedDevices.forEach { (dev, isOn) ->
        prefsRepo.setTrackedDeviceState(dev.key, isOn)
      }
      _uiState.update { st ->
        val updated =
          if (changedRelays) st.copy(liveRelayStates = workingRelayStates)
          else st
        updated.copy(deviceLiveStates = computeDeviceLiveStates(updated))
      }
    }
  }

  private suspend fun applyCommandEffectsFromApp(cmd: VoiceCommand) {
    val state = _uiState.value
    val relayMap =
      DeviceStateInference.resolveRelayMapping(
        mode = state.prefs.relayMappingMode,
        commands = state.commands,
        resolvedSlots = state.resolvedSlots,
        cachedRelays = state.prefs.detectedDeviceRelays,
      )
    val res = DeviceStateInference.inferCommandEffects(cmd, state.resolvedSlots, relayMap)
    val now = System.currentTimeMillis()
    res.deviceUpdates.forEach { (dev, effect) ->
      lastAppDeviceTriggerMs[dev] = now
      val cur = state.deviceLiveStates[dev]?.isOn ?: (state.prefs.trackedDeviceStates[dev.key] == true)
      val nextOn =
        when (effect) {
          is StateActionEffect.Explicit -> effect.isOn
          StateActionEffect.Toggle -> !cur
        }
      logInferredDeviceStates[dev] = nextOn
      deviceStateSources[dev] = DeviceStateSource.MANUAL
      prefsRepo.setTrackedDeviceState(dev.key, nextOn)
    }
    if (!state.isRemoteMode && cmd.steps.any { StepType.fromApi(it.type) == StepType.CLAP }) {
      loadClapStatus(force = true)
    }
  }

  private suspend fun applyPhraseOrCommandMatchFromText(
    text: String,
    explicitOnly: Boolean = false,
    fromLog: Boolean = false,
  ) {
    val state = _uiState.value
    val matchedCmd =
      state.commands.firstOrNull { cmd ->
        cmd.name.equals(text, ignoreCase = true) ||
          cmd.phrases.any { p -> text.contains(p, ignoreCase = true) }
      }
    if (matchedCmd != null) {
      applyCommandEffectsFromApp(matchedCmd)
      return
    }
    DeviceStateInference.inferDeviceEffectFromText(text)?.let { (dev, eff) ->
      if (explicitOnly && eff !is StateActionEffect.Explicit) return@let
      val cur = state.deviceLiveStates[dev]?.isOn ?: (state.prefs.trackedDeviceStates[dev.key] == true)
      val nextOn =
        when (eff) {
          is StateActionEffect.Explicit -> eff.isOn
          StateActionEffect.Toggle -> !cur
        }
      if (!fromLog) lastAppDeviceTriggerMs[dev] = System.currentTimeMillis()
      logInferredDeviceStates[dev] = nextOn
      deviceStateSources[dev] = if (fromLog) DeviceStateSource.LOG else DeviceStateSource.MANUAL
      prefsRepo.setTrackedDeviceState(dev.key, nextOn)
    }
  }

  private fun createLogEntry(rawText: String, forcedLevel: LogLevel? = null): LogEntry {
    val regex = Regex("^\\[([+\\d:. APM]+)] ")
    val match = regex.find(rawText)
    val time: String
    val msg: String
    if (match != null) {
      time = match.groupValues[1]
      msg = rawText.removePrefix(match.value)
    } else {
      time = SimpleDateFormat("hh:mm:ss a", Locale.US).format(Date())
      msg = rawText
    }
    val level = forcedLevel ?: classifyLog(msg)
    return LogEntry(
      id = logIdGen.getAndIncrement(),
      time = time,
      message = msg,
      level = level,
    )
  }

  private fun classifyLog(msg: String): LogLevel =
    when {
      Regex("error|fail|not found|unable|not recognized", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> LogLevel.ERR
      Regex("wake word detected", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> LogLevel.WAKE
      Regex("executed|sent wol|transcribed|connected|loaded|saved|manual", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> LogLevel.OK
      Regex("recording|processing", RegexOption.IGNORE_CASE).containsMatchIn(msg) -> LogLevel.PROC
      else -> LogLevel.ALL
    }

  fun toggleLogPaused() {
    _uiState.update { it.copy(logPaused = !it.logPaused) }
  }

  fun setLogAutoScroll(enabled: Boolean) {
    _uiState.update { it.copy(logAutoScroll = enabled) }
  }

  fun setLogSearchQuery(q: String) {
    _uiState.update { it.copy(logSearchQuery = q) }
  }

  fun setLogFilterLevel(level: LogLevel) {
    _uiState.update { it.copy(logFilterLevel = level) }
  }

  fun clearSerialLog() {
    _uiState.update { it.copy(logEntries = emptyList()) }
    viewModelScope.launch { repo.clearSerialLog() }
  }

  fun sendSayFromMonitor(text: String) {
    val clean = text.trim()
    if (clean.isEmpty()) return
    val isRemote = _uiState.value.isRemoteMode
    viewModelScope.launch {
      val res = if (isRemote) mqtt.publishSay(clean) else repo.sendSay(clean)
      res.onSuccess {
        val localEntry = createLogEntry("> $clean", LogLevel.SYS)
        _uiState.update { it.copy(logEntries = (it.logEntries + localEntry).takeLast(1000)) }
        if (!isRemote) {
          delay(400)
          pollLogOnce()
        } else {
          emitToast("Sent to assistant")
        }
      }.onFailure {
        emitToast("Failed to send text command", error = true)
      }
    }
  }

  fun buildLogTextForExport(): String =
    _uiState.value.logEntries.joinToString("\n") { "${it.time} ${it.message}" }

  // ---- Backup & Restore ----
  suspend fun generateBackupJson(): Result<String> {
    if (_uiState.value.isRemoteMode) {
      val notice = currentStrings().remoteLocalOnlyNotice
      emitToast(notice, error = true)
      return Result.failure(IllegalStateException(notice))
    }
    val res = repo.exportBackupJson()
    res.onFailure { emitToast("Export failed: ${it.message}", error = true) }
    return res
  }

  suspend fun parseBackup(json: String): Result<BackupPayload> {
    val res = repo.parseBackupJson(json)
    res.onFailure { emitToast("Invalid backup JSON file", error = true) }
    return res
  }

  fun importBackup(payload: BackupPayload, replaceExisting: Boolean) {
    if (_uiState.value.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    viewModelScope.launch {
      repo.importBackup(payload, replaceExisting)
        .onSuccess { (cmdCount, irCount) ->
          emitToast("Imported $cmdCount commands and $irCount IR signals")
          loadIrList()
          loadCommands()
        }
        .onFailure { emitToast("Import failed: ${it.message}", error = true) }
    }
  }

  fun restoreDeviceBackup() {
    val state = _uiState.value
    if (state.isRemoteMode) {
      emitToast(currentStrings().remoteLocalOnlyNotice, error = true)
      return
    }
    if (state.connectionState == ConnectionState.OFFLINE || state.connectionState == ConnectionState.UNCONFIGURED) {
      emitToast("Hub is offline", error = true)
      return
    }
    if (state.isRestoringBackup) return
    viewModelScope.launch {
      _uiState.update { it.copy(isRestoringBackup = true) }
      val res = repo.restoreDeviceBackup()
      _uiState.update { it.copy(isRestoringBackup = false) }
      res
        .onSuccess {
          emitToast(currentStrings().v63.restoreBackupSuccessToast)
          loadCommands(silent = true)
        }
        .onFailure { err ->
          val v63 = currentStrings().v63
          val msg =
            when ((err as? HttpStatusException)?.code) {
              404 -> v63.restoreBackupNoneToast
              503 -> v63.restoreBackupBusyToast
              else -> v63.restoreBackupFailToast
            }
          emitToast(msg, error = true)
        }
    }
  }

  // ---- Settings, Auto-Switch & LAN Discovery ----
  fun setConnectionMode(mode: ConnectionMode) {
    manualModeOverrideUntilNetworkChange = mode
    suppressDisconnectAlertUntilMs = System.currentTimeMillis() + 15_000L
    if (_uiState.value.prefs.connectionMode == mode) return
    viewModelScope.launch {
      prefsRepo.setConnectionMode(mode)
      val s = currentStrings()
      emitToast(if (mode == ConnectionMode.REMOTE) s.modeRemoteFull else s.modeLocalFull)
    }
  }

  fun setAutoSwitchMode(enabled: Boolean) {
    manualModeOverrideUntilNetworkChange = null
    viewModelScope.launch {
      prefsRepo.setAutoSwitchMode(enabled)
      if (enabled) {
        lastNetworkKey = currentNetworkKey()
        evaluateAutoSwitchMode(force = true)
      }
    }
  }

  fun setAlertOnHubDisconnect(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.setAlertOnHubDisconnect(enabled) }
  }

  fun setBiometricLockEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.setBiometricLockEnabled(enabled) }
  }

  fun setVoiceLanguage(tag: String) {
    viewModelScope.launch { prefsRepo.setVoiceLanguage(tag) }
  }

  fun setEnergyCurrency(currency: String) {
    viewModelScope.launch { prefsRepo.setEnergyCurrency(currency) }
  }

  fun setEnergyTariffAndCurrency(tariffPerKwh: Double, currency: String) {
    viewModelScope.launch {
      featureStore.setTariff(tariffPerKwh)
      prefsRepo.setEnergyCurrency(currency)
      emitToast("Tariff updated")
    }
  }

  fun scanLanForEsp() {
    if (_uiState.value.isScanningLan) return
    lanScanJob?.cancel()
    lanScanJob =
      viewModelScope.launch {
        _uiState.update {
          it.copy(
            isScanningLan = true,
            discoveredDevices = emptyList(),
            lanScanCompletedEmpty = false,
          )
        }
        val hits =
          EspDiscoveryManager.discoverOnLan(
            context = getApplication(),
            preferredHost = _uiState.value.prefs.espHost,
          )
        _uiState.update {
          it.copy(
            isScanningLan = false,
            discoveredDevices = hits,
            lanScanCompletedEmpty = hits.isEmpty(),
          )
        }
      }
  }

  fun selectDiscoveredEsp(ip: String) {
    suppressDisconnectAlertUntilMs = System.currentTimeMillis() + 15_000L
    _uiState.update { it.copy(lanScanCompletedEmpty = false) }
    testConnection(ip)
  }

  private fun registerNetworkMonitoring() {
    val cm = connectivityManager ?: return
    val callback =
      object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          onNetworkTopologyChanged()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
          onNetworkTopologyChanged()
        }

        override fun onLost(network: Network) {
          onNetworkTopologyChanged()
        }
      }
    networkCallback = callback
    val request =
      NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .build()
    runCatching { cm.registerNetworkCallback(request, callback) }
  }

  private fun currentNetworkKey(): String {
    val cm = connectivityManager ?: return "none"
    val active = cm.activeNetwork ?: return "none"
    val caps = cm.getNetworkCapabilities(active)
    val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    val isCell = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
    return "${active}_w${isWifi}_c${isCell}"
  }

  private fun onNetworkTopologyChanged() {
    val key = currentNetworkKey()
    if (key != lastNetworkKey) {
      lastNetworkKey = key
      manualModeOverrideUntilNetworkChange = null
      evaluateAutoSwitchMode()
    }
  }

  private fun evaluateAutoSwitchMode(force: Boolean = false) {
    val state = _uiState.value
    if (!state.prefsLoaded || !state.prefs.autoSwitchMode) return
    if (!force && manualModeOverrideUntilNetworkChange != null) return
    val mqttValid = state.prefs.toMqttConfig().isValid
    val espHost = state.prefs.espHost
    autoSwitchJob?.cancel()
    autoSwitchJob =
      viewModelScope.launch {
        delay(if (force) 60L else 450L)
        val appCtx = getApplication<Application>()
        val onWifi = EspDiscoveryManager.isWifiActive(appCtx)
        val espReachable =
          if (onWifi && espHost.isNotBlank()) {
            EspDiscoveryManager.probeHost(espHost) != null
          } else {
            false
          }
        val desiredMode =
          when {
            espReachable -> ConnectionMode.LOCAL
            mqttValid -> ConnectionMode.REMOTE
            else -> ConnectionMode.LOCAL
          }
        val currentMode = _uiState.value.prefs.connectionMode
        if (desiredMode != currentMode) {
          suppressDisconnectAlertUntilMs = System.currentTimeMillis() + 15_000L
          prefsRepo.setConnectionMode(desiredMode)
          val sm = currentStrings().smart
          emitToast(
            if (desiredMode == ConnectionMode.LOCAL) sm.autoSwitchedLocalToast
            else sm.autoSwitchedRemoteToast,
          )
        }
      }
  }

  fun handleShortcutIntent(action: String?, commandId: Int) {
    if (action.isNullOrBlank()) return
    viewModelScope.launch {
      _uiState.first { it.prefsLoaded }
      if (action == AppShortcutSyncManager.ACTION_OPEN_STRIP) {
        selectTab(AppTab.STRIP)
        return@launch
      }
      // Give the hub connection a brief moment on cold launch before dispatching hardware commands
      withTimeoutOrNull(2_800L) {
        _uiState.first { it.connectionState != ConnectionState.CONNECTING }
      }
      when (action) {
        AppShortcutSyncManager.ACTION_EVERYTHING_OFF -> executeEverythingOff()
        AppShortcutSyncManager.ACTION_STRIP_ALL_OFF -> {
          selectTab(AppTab.STRIP)
          setStripAll(false)
        }
        AppShortcutSyncManager.ACTION_RUN_COMMAND -> {
          if (commandId > 0) {
            val cmdName =
              _uiState.value.commands.firstOrNull { it.id == commandId }?.name ?: "#$commandId"
            runCommand(commandId, cmdName)
          }
        }
      }
    }
  }

  fun saveEspHost(hostInput: String) {
    suppressDisconnectAlertUntilMs = System.currentTimeMillis() + 15_000L
    viewModelScope.launch {
      prefsRepo.setEspHost(hostInput)
      _uiState.update { it.copy(connectionTestResult = null) }
      emitToast("ESP32 address saved")
    }
  }

  fun testConnection(hostInput: String) {
    val normalized = PreferencesRepository.normalizeHostInput(hostInput)
    if (normalized.isEmpty()) {
      _uiState.update { it.copy(connectionTestResult = "Please enter a valid IP address or hostname") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isTestingConnection = true, connectionTestResult = null) }
      val previous = repo.currentBaseUrl()
      repo.updateBaseUrl(normalized)
      val res = repo.getDeviceInfo()
      res.onSuccess { info ->
        prefsRepo.setEspHost(normalized)
        _uiState.update {
          it.copy(
            isTestingConnection = false,
            connectionTestResult = "Connected! IP: ${info.ip} · Wi-Fi: ${info.rssi} dBm · Wake: ${info.wake}",
            deviceInfo = info,
            connectionState = if (!it.isRemoteMode) ConnectionState.ONLINE else it.connectionState,
          )
        }
        refreshAllInitial()
      }.onFailure { err ->
        repo.updateBaseUrl(previous)
        _uiState.update {
          it.copy(
            isTestingConnection = false,
            connectionTestResult = "Connection failed: ${err.localizedMessage ?: "Unreachable"}",
          )
        }
      }
    }
  }

  fun saveMqttConfig(host: String, port: Int, user: String, pass: String, prefix: String) {
    viewModelScope.launch {
      prefsRepo.setMqttConfig(host, port, user, pass, prefix)
      _uiState.update { it.copy(mqttTestResult = null) }
      emitToast("MQTT server settings saved")
    }
  }

  fun testMqttConnection(host: String, port: Int, user: String, pass: String, prefix: String) {
    val cfg =
      MqttConfig(
        host = PreferencesRepository.normalizeMqttHost(host),
        port = port.coerceIn(1, 65535),
        username = user.trim(),
        password = pass,
        prefix = PreferencesRepository.normalizeMqttPrefix(prefix),
      )
    if (!cfg.isValid) {
      _uiState.update { it.copy(mqttTestResult = "Please enter valid MQTT host, port, and prefix") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isTestingMqtt = true, mqttTestResult = null) }
      mqtt.testConnection(cfg)
        .onSuccess { hubOnline ->
          prefsRepo.setMqttConfig(cfg.host, cfg.port, cfg.username, cfg.password, cfg.prefix)
          val msg =
            if (hubOnline) "Connected! EMQX Broker OK · ESP32 Hub ONLINE"
            else "Connected to EMQX Broker (ESP32 Hub is currently offline)"
          _uiState.update { it.copy(isTestingMqtt = false, mqttTestResult = msg) }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isTestingMqtt = false,
              mqttTestResult = "MQTT failed: ${err.localizedMessage ?: "Unreachable"}",
            )
          }
        }
    }
  }

  fun setThemeMode(mode: ThemeMode) {
    viewModelScope.launch { prefsRepo.setThemeMode(mode) }
  }

  fun setLanguage(language: AppLanguage) {
    viewModelScope.launch { prefsRepo.setLanguage(language) }
  }

  fun cycleThemeMode() {
    val current = _uiState.value.prefs.themeMode
    val next =
      when (current) {
        ThemeMode.SYSTEM -> ThemeMode.DARK
        ThemeMode.DARK -> ThemeMode.LIGHT
        ThemeMode.LIGHT -> ThemeMode.SYSTEM
      }
    setThemeMode(next)
  }

  fun setPollInterval(ms: Long) {
    viewModelScope.launch { prefsRepo.setPollIntervalMs(ms) }
  }

  fun setHapticsEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.setHapticsEnabled(enabled) }
  }

  fun setRelayMappingMode(mode: RelayMappingMode) {
    viewModelScope.launch { prefsRepo.setRelayMappingMode(mode) }
  }

  // ---- App Updates (Smart Caching, Rate-Limit Guard & In-App Download) ----
  fun saveUpdateConfig(url: String, autoCheck: Boolean) {
    viewModelScope.launch {
      prefsRepo.setUpdateCheckConfig(url, autoCheck)
      emitToast(currentStrings().update.urlSavedToast)
    }
  }

  fun setAutoCheckUpdates(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.setAutoCheckUpdates(enabled) }
  }

  fun checkForUpdates(manual: Boolean = true, overrideUrl: String? = null) {
    val prefs = _uiState.value.prefs
    val targetUrl = (overrideUrl ?: prefs.updateCheckUrl).trim()
    if (targetUrl.isBlank()) {
      if (manual) {
        _uiState.update {
          it.copy(updateCheckStatus = UpdateCheckStatus.Error(currentStrings().update.enterUrlError))
        }
      }
      return
    }
    if (_uiState.value.isCheckingUpdate) return

    val now = System.currentTimeMillis()
    val cooldownMs = 6L * 60L * 60L * 1000L
    if (!manual && prefs.cachedUpdateJson.isNotBlank() && now - prefs.lastUpdateCheckMs < cooldownMs) {
      val cachedInfo =
        runCatching {
          AppUpdateChecker.parseUpdateResponse(
            jsonBody = prefs.cachedUpdateJson,
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME,
          )
        }.getOrNull()
      if (cachedInfo != null) {
        val nextStatus =
          if (cachedInfo.isUpdateAvailable) UpdateCheckStatus.Available(cachedInfo)
          else UpdateCheckStatus.UpToDate(cachedInfo.versionName)
        val showLaunchDialog =
          cachedInfo.isUpdateAvailable && cachedInfo.versionName != prefs.skippedUpdateVersion
        _uiState.update {
          it.copy(
            updateCheckStatus = nextStatus,
            pendingUpdateDialog = if (showLaunchDialog) cachedInfo else it.pendingUpdateDialog,
          )
        }
        return
      }
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isCheckingUpdate = true) }
      if (manual && overrideUrl != null && targetUrl != _uiState.value.prefs.updateCheckUrl) {
        prefsRepo.setUpdateCheckConfig(targetUrl, _uiState.value.prefs.autoCheckUpdates)
      }
      val activePrefs = _uiState.value.prefs
      updateChecker
        .checkForUpdateWithCache(
          rawSourceUrl = targetUrl,
          cachedEtag = if (targetUrl == activePrefs.updateCheckUrl) activePrefs.updateEtag else "",
          cachedJson = if (targetUrl == activePrefs.updateCheckUrl) activePrefs.cachedUpdateJson else "",
        )
        .onSuccess { outcome ->
          prefsRepo.setUpdateCheckCache(
            checkedAtMs = System.currentTimeMillis(),
            etag = outcome.etag,
            rawJson = outcome.rawJson,
          )
          val info = outcome.info
          val nextStatus =
            if (info.isUpdateAvailable) UpdateCheckStatus.Available(info)
            else UpdateCheckStatus.UpToDate(info.versionName)
          val showLaunchDialog =
            !manual &&
              info.isUpdateAvailable &&
              info.versionName != _uiState.value.prefs.skippedUpdateVersion
          _uiState.update {
            it.copy(
              isCheckingUpdate = false,
              updateCheckStatus = nextStatus,
              pendingUpdateDialog = if (showLaunchDialog) info else it.pendingUpdateDialog,
            )
          }
        }
        .onFailure { err ->
          if (!manual && activePrefs.cachedUpdateJson.isNotBlank()) {
            val cachedInfo =
              runCatching {
                AppUpdateChecker.parseUpdateResponse(
                  jsonBody = activePrefs.cachedUpdateJson,
                  currentVersionCode = BuildConfig.VERSION_CODE,
                  currentVersionName = BuildConfig.VERSION_NAME,
                )
              }.getOrNull()
            if (cachedInfo != null) {
              val nextStatus =
                if (cachedInfo.isUpdateAvailable) UpdateCheckStatus.Available(cachedInfo)
                else UpdateCheckStatus.UpToDate(cachedInfo.versionName)
              val showLaunchDialog =
                cachedInfo.isUpdateAvailable && cachedInfo.versionName != activePrefs.skippedUpdateVersion
              _uiState.update {
                it.copy(
                  isCheckingUpdate = false,
                  updateCheckStatus = nextStatus,
                  pendingUpdateDialog = if (showLaunchDialog) cachedInfo else it.pendingUpdateDialog,
                )
              }
              return@onFailure
            }
          }
          val u = currentStrings().update
          val msg =
            if (err is UpdateRateLimitException) u.rateLimitError
            else "${u.checkFailedPrefix}: ${err.localizedMessage ?: "Error"}"
          _uiState.update {
            it.copy(
              isCheckingUpdate = false,
              updateCheckStatus = if (manual) UpdateCheckStatus.Error(msg) else it.updateCheckStatus,
            )
          }
        }
    }
  }

  fun dismissUpdateDialog(skipThisVersion: Boolean = false) {
    val version = _uiState.value.pendingUpdateDialog?.versionName
    _uiState.update { it.copy(pendingUpdateDialog = null) }
    if (skipThisVersion && !version.isNullOrBlank()) {
      viewModelScope.launch { prefsRepo.setSkippedUpdateVersion(version) }
    }
  }

  fun startUpdateDownload(
    info: AppUpdateInfo,
    onFallbackBrowser: (String) -> Unit,
  ) {
    val url = info.downloadUrl.trim()
    if (!AppUpdateChecker.isSafeHttpUrl(url)) return
    if (!url.contains(".apk", ignoreCase = true)) {
      onFallbackBrowser(url)
      return
    }
    val dm = getApplication<Application>().getSystemService(DownloadManager::class.java)
    if (dm == null) {
      onFallbackBrowser(url)
      return
    }

    val fileName = "VoiceHub-v${info.versionName.ifBlank { "latest" }}.apk"
    val enqueueResult =
      runCatching {
        val req =
          DownloadManager.Request(Uri.parse(url)).apply {
            setTitle("Voice Hub v${info.versionName}")
            setDescription(currentStrings().update.downloadingText)
            setMimeType("application/vnd.android.package-archive")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setAllowedOverMetered(true)
            setAllowedOverRoaming(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
          }
        dm.enqueue(req)
      }

    val downloadId = enqueueResult.getOrElse {
      onFallbackBrowser(url)
      return
    }

    _uiState.update {
      it.copy(apkDownloadState = ApkDownloadState.Downloading(downloadId, 0, 0L, 0L))
    }

    downloadMonitorJob?.cancel()
    downloadMonitorJob =
      viewModelScope.launch {
        val query = DownloadManager.Query().setFilterById(downloadId)
        while (isActive) {
          var status = DownloadManager.STATUS_PENDING
          var downloaded = 0L
          var total = 0L
          var found = false
          runCatching {
            dm.query(query)?.use { cursor ->
              if (cursor.moveToFirst()) {
                found = true
                val sIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val dIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val tIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                if (sIdx >= 0) status = cursor.getInt(sIdx)
                if (dIdx >= 0) downloaded = cursor.getLong(dIdx).coerceAtLeast(0L)
                if (tIdx >= 0) total = cursor.getLong(tIdx).coerceAtLeast(0L)
              }
            }
          }
          if (!found) {
            _uiState.update {
              it.copy(apkDownloadState = ApkDownloadState.Failed(currentStrings().update.downloadFailedText))
            }
            break
          }
          when (status) {
            DownloadManager.STATUS_SUCCESSFUL -> {
              _uiState.update {
                it.copy(apkDownloadState = ApkDownloadState.Completed(downloadId, fileName))
              }
              break
            }
            DownloadManager.STATUS_FAILED -> {
              _uiState.update {
                it.copy(apkDownloadState = ApkDownloadState.Failed(currentStrings().update.downloadFailedText))
              }
              break
            }
            else -> {
              val pct =
                if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                else 0
              _uiState.update {
                it.copy(
                  apkDownloadState = ApkDownloadState.Downloading(downloadId, pct, downloaded, total),
                )
              }
            }
          }
          delay(350L)
        }
      }
  }

  fun resetApkDownloadState() {
    downloadMonitorJob?.cancel()
    _uiState.update { it.copy(apkDownloadState = ApkDownloadState.Idle) }
  }

  // ---- Full App Settings & Strip Backup ----
  suspend fun exportAppSettingsJson(): Result<String> =
    runCatching {
      val sNow = _uiState.value
      val p = sNow.prefs
      val isoFormatter =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }
      val payload =
        FullAppBackupPayload(
          app = "voice-hub-app-settings",
          version = 1,
          exported = isoFormatter.format(Date()),
          settings =
            AppSettingsBackup(
              connectionMode = p.connectionMode.name,
              espHost = p.espHost,
              mqttHost = p.mqttHost,
              mqttPort = p.mqttPort,
              mqttUser = p.mqttUser,
              mqttPass = p.mqttPass,
              mqttPrefix = p.mqttPrefix,
              themeMode = p.themeMode.name,
              language = p.language.name,
              pollIntervalMs = p.pollIntervalMs,
              hapticsEnabled = p.hapticsEnabled,
              relayMappingMode = p.relayMappingMode.name,
              outletNames = p.outletNames.mapKeys { it.key.toString() },
              pinnedSlots = p.pinnedSlots.mapKeys { it.key.key },
              hiddenCommandIds = p.hiddenCommandIds.toList().sorted(),
              categoryOrder = p.categoryOrder,
              openCategories = p.openCategories.toList(),
              updateCheckUrl = p.updateCheckUrl,
              autoCheckUpdates = p.autoCheckUpdates,
              autoSwitchMode = p.autoSwitchMode,
              alertOnHubDisconnect = p.alertOnHubDisconnect,
              energyCurrency = p.energyCurrency,
              biometricLockEnabled = p.biometricLockEnabled,
              voiceLanguage = p.voiceLanguage,
            ),
          stripConfig = sNow.stripConfig,
        )
      repo.moshi.adapter(FullAppBackupPayload::class.java).indent("  ").toJson(payload)
    }

  fun parseAppSettingsJson(json: String): Result<FullAppBackupPayload> =
    runCatching {
      val adapter = repo.moshi.adapter(FullAppBackupPayload::class.java)
      val payload = adapter.fromJson(json.trim()) ?: throw IllegalArgumentException("Invalid JSON")
      if (payload.app != "voice-hub-app-settings") {
        throw IllegalArgumentException("Unrecognized app backup format")
      }
      payload
    }

  fun importAppSettings(payload: FullAppBackupPayload) {
    viewModelScope.launch {
      runCatching {
        prefsRepo.importPreferences(payload.settings)
        featureStore.replaceConfig(payload.stripConfig)
      }.onSuccess {
        emitToast(currentStrings().v63.appBackupImportedToast)
      }.onFailure {
        emitToast(currentStrings().v63.appBackupInvalidToast, error = true)
      }
    }
  }

  // ---- Voltra Power Strip Features & Direct Mode Actions ----
  private suspend fun onLiveStripTelemetrySample(strip: StripStatus) {
    val now = System.currentTimeMillis()
    val prevMs = lastEnergySampleMs
    lastEnergySampleMs = now
    val elapsedSec = if (prevMs > 0L) ((now - prevMs) / 1000.0).coerceIn(0.5, 30.0) else 2.0

    val sNow = _uiState.value
    strip.o.take(4).forEachIndexed { idx, outlet ->
      val healthyNow = outlet.isHealthy
      if (prevOutletHealthy[idx] && !healthyNow && (now - lastFaultAlertMs[idx]) >= 120_000L) {
        lastFaultAlertMs[idx] = now
        val outletName =
          sNow.prefs.outletNames[idx] ?: "${currentStrings().outletDefaultPrefix} ${idx + 1}"
        val sm = currentStrings().smart
        val body = "$outletName ${sm.notifOutletFaultBody}"
        featureStore.appendAlert(sm.notifOutletFaultTitle, body, isWarning = true)
        DirectStripNotifications.postAlert(
          context = getApplication(),
          id = 52000 + idx,
          title = sm.notifOutletFaultTitle,
          body = body,
          isUrgent = true,
        )
      }
      prevOutletHealthy[idx] = healthyNow
    }
    featureStore.recordTelemetryEnergy(strip.o, elapsedSec, now)
    val eval =
      automationEngine.evaluateTelemetry(
        strip = strip,
        config = sNow.stripConfig,
        outletNames = sNow.prefs.outletNames,
        nowMs = now,
      )
    handleAutomationEvaluation(eval)
    updateAutoTimerCountdowns(now)
  }

  private fun updateAutoTimerCountdowns(nowMs: Long = System.currentTimeMillis()) {
    val cfg = _uiState.value.stripConfig
    val map = buildMap {
      for (i in 0..3) {
        automationEngine.remainingAutoTimerSeconds(i, cfg, nowMs)?.let { put(i, it) }
      }
    }
    if (map != _uiState.value.autoTimerRemainingSec) {
      _uiState.update { it.copy(autoTimerRemainingSec = map) }
    }
  }

  private suspend fun handleAutomationEvaluation(eval: AutomationEvaluationResult) {
    eval.commands.forEach { cmd ->
      val action = if (cmd.turnOn) "on" else "off"
      dispatchStripCommand(cmd.outletNumber, action).onSuccess {
        featureStore.appendAlert(cmd.reasonTitle, cmd.reasonDetail, isWarning = cmd.isWarning)
        DirectStripNotifications.postAlert(
          context = getApplication(),
          id = (System.currentTimeMillis() % 100000).toInt(),
          title = cmd.reasonTitle,
          body = cmd.reasonDetail,
          isUrgent = cmd.isWarning,
        )
        if (cmd.markScheduleId != null) {
          featureStore.updateConfig { cfg ->
            cfg.copy(
              schedules =
                cfg.schedules.map { sc ->
                  if (sc.id == cmd.markScheduleId) {
                    sc.copy(
                      lastTriggeredKey = cmd.scheduleMinuteKey ?: sc.lastTriggeredKey,
                      enabled = if (cmd.disableOneTimeScheduleId == sc.id) false else sc.enabled,
                    )
                  } else sc
                },
            )
          }
        }
      }
    }
    eval.notifications.forEach { note ->
      featureStore.appendAlert(note.title, note.detail, isWarning = note.isWarning)
      DirectStripNotifications.postAlert(
        context = getApplication(),
        id = (System.currentTimeMillis() % 100000).toInt(),
        title = note.title,
        body = note.detail,
        isUrgent = note.isWarning,
      )
    }
  }

  fun setStripConnectionMode(mode: StripConnectionMode) {
    viewModelScope.launch {
      featureStore.setConnectionMode(mode)
      if (mode == StripConnectionMode.DIRECT_LAN) {
        DirectStripServer.start()
        if (isAppForeground.value) {
          DirectStripService.start(getApplication())
        }
      } else {
        DirectStripService.stop(getApplication())
      }
    }
  }

  fun restartDirectStripServer() {
    DirectStripServer.restart()
    if (isAppForeground.value) {
      DirectStripService.start(getApplication())
    }
    emitToast("Restarted direct server on :10086")
  }

  fun setStripLayoutMode(mode: StripLayoutMode) {
    viewModelScope.launch { featureStore.setLayoutMode(mode) }
  }

  fun navigateStripSubRoute(route: StripSubRoute) {
    _uiState.update { it.copy(stripSubRoute = route) }
    if (route == StripSubRoute.ALERTS) {
      viewModelScope.launch { featureStore.markAllAlertsRead() }
    }
  }

  fun setStripName(name: String) {
    viewModelScope.launch {
      featureStore.setStripName(name)
      emitToast("Strip name updated")
    }
  }

  fun setDoubleTapGuard(enabled: Boolean) {
    viewModelScope.launch {
      featureStore.updateConfig { it.copy(doubleTapGuard = enabled) }
    }
  }

  fun toggleLockedTarget(target: Int) {
    viewModelScope.launch {
      featureStore.updateConfig { cfg ->
        val set = cfg.lockedTargets.toMutableSet()
        if (!set.add(target)) set.remove(target)
        cfg.copy(lockedTargets = set.toList().sorted())
      }
    }
  }

  fun setKeepHubOutletOn(enabled: Boolean) {
    viewModelScope.launch {
      featureStore.updateConfig { it.copy(keepHubOutletOnInEverythingOff = enabled) }
    }
  }

  fun toggleConfirmOffOutlet(outletIndex: Int) {
    if (outletIndex !in 0..3) return
    viewModelScope.launch {
      featureStore.updateConfig { cfg ->
        val set = cfg.confirmOffOutlets.toMutableSet()
        if (!set.add(outletIndex)) set.remove(outletIndex)
        cfg.copy(confirmOffOutlets = set.toList().sorted())
      }
    }
  }

  fun setEnergyTariff(egpPerKwh: Double) {
    viewModelScope.launch {
      featureStore.setTariff(egpPerKwh)
      emitToast("Tariff updated")
    }
  }

  fun saveStripRoom(room: StripRoom) {
    viewModelScope.launch {
      featureStore.updateConfig { cfg ->
        val list = cfg.rooms.toMutableList()
        val idx = list.indexOfFirst { it.id == room.id }
        if (idx >= 0) list[idx] = room else list += room
        cfg.copy(rooms = list)
      }
      emitToast("Room saved")
    }
  }

  fun deleteStripRoom(id: String) {
    viewModelScope.launch {
      featureStore.updateConfig { cfg -> cfg.copy(rooms = cfg.rooms.filterNot { it.id == id }) }
    }
  }

  fun setRoomOutletsState(room: StripRoom, turnOn: Boolean) {
    val state = _uiState.value
    val strip = state.activeStripStatus
    if (strip == null || !strip.on) {
      emitToast(
        if (state.isDirectStripMode) currentStrings().strip.directStripNotConnected else "Power strip offline",
        error = true,
      )
      return
    }
    viewModelScope.launch {
      val action = if (turnOn) "on" else "off"
      room.outletIndices.distinct().filter { it in 0..3 }.forEach { idx ->
        dispatchStripCommand(idx + 1, action)
        delay(80L)
      }
      if (!state.isRemoteMode && !state.isDirectStripMode) {
        delay(650L)
        pollStripOnce()
      }
    }
  }

  fun saveStripSchedule(schedule: StripSchedule) {
    viewModelScope.launch {
      featureStore.updateConfig { cfg ->
        val list = cfg.schedules.toMutableList()
        val idx = list.indexOfFirst { it.id == schedule.id }
        if (idx >= 0) list[idx] = schedule else list += schedule
        cfg.copy(schedules = list)
      }
      emitToast("Schedule saved")
    }
  }

  fun toggleStripSchedule(id: String, enabled: Boolean) {
    viewModelScope.launch {
      featureStore.updateConfig { cfg ->
        cfg.copy(schedules = cfg.schedules.map { if (it.id == id) it.copy(enabled = enabled) else it })
      }
    }
  }

  fun deleteStripSchedule(id: String) {
    viewModelScope.launch {
      featureStore.updateConfig { cfg -> cfg.copy(schedules = cfg.schedules.filterNot { it.id == id }) }
    }
  }

  fun toggleSmartTimerHour(outletIndex: Int, hour: Int) {
    if (outletIndex !in 0..3 || hour !in 0..23) return
    viewModelScope.launch {
      featureStore.updateConfig { cfg ->
        cfg.copy(
          smartTimers =
            cfg.smartTimers.map { st ->
              if (st.outletIndex == outletIndex) {
                val hours = st.activeHours.toMutableSet()
                if (!hours.add(hour)) hours.remove(hour)
                st.copy(activeHours = hours.toList().sorted())
              } else st
            },
        )
      }
    }
  }

  fun setSmartTimerEnabled(outletIndex: Int, enabled: Boolean) {
    if (outletIndex !in 0..3) return
    viewModelScope.launch {
      featureStore.updateConfig { cfg ->
        cfg.copy(
          smartTimers =
            cfg.smartTimers.map { st ->
              if (st.outletIndex == outletIndex) st.copy(enabled = enabled) else st
            },
        )
      }
    }
  }

  fun setSmartTimerAllHours(outletIndex: Int, active: Boolean) {
    if (outletIndex !in 0..3) return
    viewModelScope.launch {
      featureStore.updateConfig { cfg ->
        cfg.copy(
          smartTimers =
            cfg.smartTimers.map { st ->
              if (st.outletIndex == outletIndex) st.copy(activeHours = if (active) (0..23).toList() else emptyList())
              else st
            },
        )
      }
    }
  }

  fun saveAutoTimer(rule: AutoTimerRule) {
    automationEngine.resetTimersForOutlet(rule.outletIndex)
    viewModelScope.launch {
      featureStore.updateConfig { cfg ->
        cfg.copy(
          autoTimers =
            cfg.autoTimers.map { cur -> if (cur.outletIndex == rule.outletIndex) rule else cur },
        )
      }
    }
  }

  fun savePowerAutomation(rule: PowerAutomationRule) {
    viewModelScope.launch {
      featureStore.updateConfig { cfg ->
        val list = cfg.powerAutomations.toMutableList()
        val idx = list.indexOfFirst { it.id == rule.id }
        if (idx >= 0) list[idx] = rule else list += rule
        cfg.copy(powerAutomations = list)
      }
      emitToast("Automation saved")
    }
  }

  fun togglePowerAutomation(id: String, enabled: Boolean) {
    viewModelScope.launch {
      featureStore.updateConfig { cfg ->
        cfg.copy(
          powerAutomations = cfg.powerAutomations.map { if (it.id == id) it.copy(enabled = enabled) else it },
        )
      }
    }
  }

  fun deletePowerAutomation(id: String) {
    viewModelScope.launch {
      featureStore.updateConfig { cfg ->
        cfg.copy(powerAutomations = cfg.powerAutomations.filterNot { it.id == id })
      }
    }
  }

  fun saveVoltageProtection(cfg: VoltageProtectionConfig) {
    viewModelScope.launch {
      featureStore.updateConfig { it.copy(voltageProtection = cfg) }
      emitToast("Voltage protection updated")
    }
  }

  fun saveCurrentProtection(cfg: CurrentProtectionConfig) {
    viewModelScope.launch {
      featureStore.updateConfig { it.copy(currentProtection = cfg) }
      emitToast("Current protection updated")
    }
  }

  fun clearStripAlerts() {
    viewModelScope.launch { featureStore.clearAlerts() }
  }

  override fun onCleared() {
    networkCallback?.let { cb ->
      runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
    }
    networkCallback = null
    mqtt.disconnect()
    super.onCleared()
  }
}
