package com.example

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.ElectricalServices
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ElectricalServices
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.ConnectionMode
import com.example.data.model.StripSubRoute
import com.example.data.remote.AppUpdateChecker
import com.example.shortcuts.AppShortcutSyncManager
import com.example.ui.screens.CommandsScreen
import com.example.ui.screens.ControlScreen
import com.example.ui.screens.MaintenanceScreen
import com.example.ui.screens.SettingsBottomSheet
import com.example.ui.screens.StripScreen
import com.example.ui.screens.VoiceHubSplashOverlay
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalVoiceHubColors
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VoiceHubTheme
import com.example.ui.viewmodel.ApkDownloadState
import com.example.ui.viewmodel.AppTab
import com.example.ui.viewmodel.UpdateCheckStatus
import com.example.ui.viewmodel.VoiceHubViewModel
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private data class PendingShortcut(
  val seq: Int,
  val action: String,
  val commandId: Int,
)

class MainActivity : FragmentActivity() {
  private var shortcutSeq = 0
  private var pendingShortcutEvent by mutableStateOf<PendingShortcut?>(null)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    extractShortcutIntent(intent)?.let { pendingShortcutEvent = it }
    setContent {
      val vm: VoiceHubViewModel = viewModel()
      val uiState by vm.uiState.collectAsStateWithLifecycle()
      val lifecycleOwner = LocalLifecycleOwner.current
      var splashMinDelayDone by rememberSaveable { mutableStateOf(false) }

      DisposableEffect(lifecycleOwner, vm) {
        val observer =
          LifecycleEventObserver { _, event ->
            when (event) {
              Lifecycle.Event.ON_START -> vm.setAppForeground(true)
              Lifecycle.Event.ON_STOP -> vm.setAppForeground(false)
              else -> Unit
            }
          }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
      }

      LaunchedEffect(Unit) {
        delay(850L)
        splashMinDelayDone = true
      }

      val currentShortcut = pendingShortcutEvent
      LaunchedEffect(currentShortcut) {
        if (currentShortcut != null) {
          pendingShortcutEvent = null
          vm.handleShortcutIntent(currentShortcut.action, currentShortcut.commandId)
        }
      }

      val showSplash = !splashMinDelayDone || !uiState.prefsLoaded

      VoiceHubTheme(
        themeMode = uiState.prefs.themeMode,
        language = uiState.prefs.language,
      ) {
        Box(modifier = Modifier.fillMaxSize()) {
          VoiceHubApp(viewModel = vm)
          AnimatedVisibility(
            visible = showSplash,
            exit =
              fadeOut(animationSpec = tween(220)) +
                scaleOut(targetScale = 1.04f, animationSpec = tween(220)),
          ) {
            VoiceHubSplashOverlay(language = uiState.prefs.language)
          }
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractShortcutIntent(intent)?.let { pendingShortcutEvent = it }
  }

  private fun extractShortcutIntent(intent: Intent?): PendingShortcut? {
    val action = intent?.getStringExtra(AppShortcutSyncManager.EXTRA_SHORTCUT_ACTION) ?: return null
    val cmdId = intent.getIntExtra(AppShortcutSyncManager.EXTRA_SHORTCUT_COMMAND_ID, -1)
    intent.removeExtra(AppShortcutSyncManager.EXTRA_SHORTCUT_ACTION)
    intent.removeExtra(AppShortcutSyncManager.EXTRA_SHORTCUT_COMMAND_ID)
    return PendingShortcut(++shortcutSeq, action, cmdId)
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceHubApp(viewModel: VoiceHubViewModel) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current
  var showSettings by remember { mutableStateOf(false) }
  var lastToastIsError by remember { mutableStateOf(false) }

  LaunchedEffect(viewModel) {
    viewModel.toastEvents.collect { event ->
      lastToastIsError = event.isError
      snackbarHostState.currentSnackbarData?.dismiss()
      snackbarHostState.showSnackbar(
        message = event.message,
        duration = SnackbarDuration.Short,
      )
    }
  }

  BackHandler(
    enabled = uiState.activeTab != AppTab.CONTROL &&
      !(uiState.activeTab == AppTab.STRIP && uiState.stripSubRoute != StripSubRoute.NONE),
  ) {
    viewModel.selectTab(AppTab.CONTROL)
  }

  val tabs = AppTab.entries
  val pagerState = rememberPagerState(initialPage = uiState.activeTab.ordinal) { tabs.size }

  LaunchedEffect(pagerState) {
    snapshotFlow { pagerState.settledPage }
      .distinctUntilChanged()
      .collect { page ->
        val swipedTab = tabs[page]
        if (uiState.activeTab != swipedTab) {
          viewModel.selectTab(swipedTab)
        }
      }
  }

  LaunchedEffect(uiState.activeTab) {
    val targetPage = uiState.activeTab.ordinal
    if (pagerState.currentPage != targetPage && !pagerState.isScrollInProgress) {
      pagerState.animateScrollToPage(targetPage)
    }
  }

  val navItems =
    listOf(
      Triple(AppTab.CONTROL, s.navControl, Icons.Rounded.Tune to Icons.Outlined.Tune),
      Triple(AppTab.COMMANDS, s.navCommands, Icons.Rounded.GraphicEq to Icons.Outlined.GraphicEq),
      Triple(AppTab.STRIP, s.navStrip, Icons.Rounded.ElectricalServices to Icons.Outlined.ElectricalServices),
      Triple(AppTab.MAINTENANCE, s.navTools, Icons.Rounded.Build to Icons.Outlined.Build),
    )

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val isExpanded = maxWidth >= 840.dp

    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      topBar = {
        Surface(
          color = MaterialTheme.colorScheme.background,
          contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
          Row(
            modifier =
              Modifier
                .windowInsetsPadding(TopAppBarDefaults.windowInsets)
                .fillMaxWidth()
                .height(52.dp)
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp),
              )
              Spacer(Modifier.width(5.dp))
              Text(
                text = s.appName,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
              )
            }

            ConnectionModeSwitcherPill(
              mode = uiState.prefs.connectionMode,
              localLabel = s.modeLocalShort,
              remoteLabel = s.modeRemoteShort,
              onSelectMode = viewModel::setConnectionMode,
            )
            IconButton(
              onClick = { viewModel.cycleThemeMode() },
              modifier = Modifier.testTag("topbar_theme_button"),
            ) {
              val themeIcon =
                when (uiState.prefs.themeMode) {
                  ThemeMode.SYSTEM -> Icons.Rounded.SettingsSuggest
                  ThemeMode.LIGHT -> Icons.Rounded.LightMode
                  ThemeMode.DARK -> Icons.Rounded.DarkMode
                }
              Icon(
                imageVector = themeIcon,
                contentDescription = stringResource(R.string.cd_theme_toggle),
                modifier = Modifier.size(20.dp),
              )
            }
            IconButton(
              onClick = { showSettings = true },
              modifier = Modifier.testTag("topbar_settings_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.Rounded.Settings,
                  contentDescription = stringResource(R.string.cd_settings),
                  modifier = Modifier.size(20.dp),
                )
                if (uiState.updateCheckStatus is UpdateCheckStatus.Available) {
                  Box(
                    modifier =
                      Modifier
                        .align(Alignment.TopEnd)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ext.ok)
                        .testTag("topbar_update_badge"),
                  )
                }
              }
            }
          }
        }
      },
      bottomBar = {
        if (!isExpanded) {
          NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.height(68.dp),
          ) {
            navItems.forEach { (tab, label, icons) ->
              val selected = uiState.activeTab == tab
              NavigationBarItem(
                selected = selected,
                onClick = {
                  viewModel.selectTab(tab)
                  scope.launch { pagerState.animateScrollToPage(tab.ordinal) }
                },
                icon = {
                  Icon(
                    imageVector = if (selected) icons.first else icons.second,
                    contentDescription = label,
                    modifier = Modifier.size(22.dp),
                  )
                },
                label = {
                  Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                modifier = Modifier.testTag("nav_tab_${tab.route}"),
              )
            }
          }
        }
      },
      snackbarHost = {
        SnackbarHost(hostState = snackbarHostState) { data ->
          Snackbar(
            snackbarData = data,
            containerColor = if (lastToastIsError) ext.bad else MaterialTheme.colorScheme.onBackground,
            contentColor = if (lastToastIsError) Color.White else MaterialTheme.colorScheme.background,
          )
        }
      },
    ) { innerPadding ->
      Row(
        modifier = Modifier.fillMaxSize().padding(innerPadding),
      ) {
        if (isExpanded) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxHeight(),
          ) {
            navItems.forEach { (tab, label, icons) ->
              val selected = uiState.activeTab == tab
              NavigationRailItem(
                selected = selected,
                onClick = {
                  viewModel.selectTab(tab)
                  scope.launch { pagerState.animateScrollToPage(tab.ordinal) }
                },
                icon = {
                  Icon(
                    imageVector = if (selected) icons.first else icons.second,
                    contentDescription = label,
                  )
                },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.testTag("rail_tab_${tab.route}"),
              )
            }
          }
        }

        Box(
          modifier = Modifier.weight(1f).fillMaxHeight(),
          contentAlignment = Alignment.TopCenter,
        ) {
          Box(
            modifier = Modifier.widthIn(max = 860.dp).fillMaxSize(),
          ) {
            HorizontalPager(
              state = pagerState,
              key = { tabs[it].ordinal },
              beyondViewportPageCount = 1,
              modifier = Modifier.fillMaxSize().testTag("main_tab_pager"),
            ) { page ->
              val isVisiblePage by remember(pagerState, page) {
                derivedStateOf { pagerState.currentPage == page }
              }
              when (tabs[page]) {
                AppTab.CONTROL ->
                  ControlScreen(
                    uiState = uiState,
                    onOpenSettings = { showSettings = true },
                    onPressDevice = viewModel::pressControlDevice,
                    onToggleRelays = viewModel::toggleRelays1And2,
                    onFlipDeviceState = viewModel::flipTrackedDeviceState,
                    onToggleClap = viewModel::toggleClapControl,
                    onToggleOutlet = viewModel::toggleStripOutlet,
                    onRenameOutlet = viewModel::renameOutlet,
                    onStripAll = viewModel::setStripAll,
                    onPcAction = viewModel::triggerPcSlot,
                    onPinCommand = viewModel::pinCommandToSlot,
                    onUnpinSlot = viewModel::unpinSlot,
                    onToggleHideCommand = viewModel::toggleHideCommand,
                    onExecuteKillAll = viewModel::executeEverythingOff,
                    onSendPhrase = viewModel::sendAssistantPhrase,
                  )
                AppTab.COMMANDS ->
                  CommandsScreen(
                    uiState = uiState,
                    onSearchChange = viewModel::setCommandSearchQuery,
                    onToggleCategory = viewModel::toggleCategoryOpen,
                    onSetAllCategories = viewModel::setAllCategoriesOpen,
                    onMoveCategory = viewModel::moveCategory,
                    onSaveCommand = viewModel::saveCommand,
                    onRunCommand = viewModel::runCommand,
                    onDeleteCommand = viewModel::deleteCommand,
                    onClearAllCommands = viewModel::clearAllCommands,
                    onToggleHeardOpen = viewModel::toggleHeardOpen,
                    onRefreshHeard = viewModel::refreshHeardManual,
                    onClearHeard = viewModel::clearHeard,
                    onSetHeardEnabled = viewModel::setHeardEnabled,
                    onShowToast = { msg ->
                      scope.launch {
                        lastToastIsError = false
                        snackbarHostState.showSnackbar(msg)
                      }
                    },
                  )
                AppTab.STRIP ->
                  StripScreen(
                    uiState = uiState,
                    isVisibleTab = isVisiblePage,
                    onToggleOutlet = viewModel::toggleStripOutlet,
                    onToggleMasterHub = viewModel::toggleStripMasterHub,
                    onRenameOutlet = viewModel::renameOutlet,
                    onRefreshManual = viewModel::refreshStripManual,
                    onFetchRaw = viewModel::fetchStripRaw,
                    onSelectConnectionMode = viewModel::setStripConnectionMode,
                    onRestartDirectServer = viewModel::restartDirectStripServer,
                    onSelectLayoutMode = viewModel::setStripLayoutMode,
                    onNavigateSubRoute = viewModel::navigateStripSubRoute,
                    onSetStripName = viewModel::setStripName,
                    onSetDoubleTapGuard = viewModel::setDoubleTapGuard,
                    onToggleLockedTarget = viewModel::toggleLockedTarget,
                    onSetKeepHubOutletOn = viewModel::setKeepHubOutletOn,
                    onToggleConfirmOffOutlet = viewModel::toggleConfirmOffOutlet,
                    onSetEnergyTariffAndCurrency = viewModel::setEnergyTariffAndCurrency,
                    onSaveRoom = viewModel::saveStripRoom,
                    onDeleteRoom = viewModel::deleteStripRoom,
                    onSetRoomOutlets = viewModel::setRoomOutletsState,
                    onSaveSchedule = viewModel::saveStripSchedule,
                    onToggleSchedule = viewModel::toggleStripSchedule,
                    onDeleteSchedule = viewModel::deleteStripSchedule,
                    onToggleSmartTimerHour = viewModel::toggleSmartTimerHour,
                    onSetSmartTimerEnabled = viewModel::setSmartTimerEnabled,
                    onSetSmartTimerAllHours = viewModel::setSmartTimerAllHours,
                    onSaveAutoTimer = viewModel::saveAutoTimer,
                    onSavePowerAutomation = viewModel::savePowerAutomation,
                    onTogglePowerAutomation = viewModel::togglePowerAutomation,
                    onDeletePowerAutomation = viewModel::deletePowerAutomation,
                    onSaveVoltageProtection = viewModel::saveVoltageProtection,
                    onSaveCurrentProtection = viewModel::saveCurrentProtection,
                    onClearAlerts = viewModel::clearStripAlerts,
                    onShowToast = { msg, err ->
                      scope.launch {
                        lastToastIsError = err
                        snackbarHostState.showSnackbar(msg)
                      }
                    },
                  )
                AppTab.MAINTENANCE ->
                  MaintenanceScreen(
                    uiState = uiState,
                    onSelectSubTab = viewModel::selectMaintSubTab,
                    onToggleLogPaused = viewModel::toggleLogPaused,
                    onSetLogAutoScroll = viewModel::setLogAutoScroll,
                    onLogSearchChange = viewModel::setLogSearchQuery,
                    onLogFilterChange = viewModel::setLogFilterLevel,
                    onClearLog = viewModel::clearSerialLog,
                    onSendSay = viewModel::sendSayFromMonitor,
                    logTextForExport = viewModel::buildLogTextForExport,
                    onSyncTime = viewModel::syncDeviceTimeManual,
                    onRebootDevice = viewModel::rebootDevice,
                    onStartIrLearn = viewModel::startIrLearn,
                    onTestPendingIr = viewModel::testPendingIr,
                    onSaveCapturedIr = viewModel::saveCapturedIr,
                    onSendIrSignal = viewModel::sendIrSignal,
                    onRenameIrSignal = viewModel::renameIrSignal,
                    onDeleteIrSignal = viewModel::deleteIrSignal,
                    onSaveIrPins = viewModel::saveIrConfig,
                    onSaveMicConfig = viewModel::saveMicConfig,
                    onSaveClapConfig = viewModel::saveClapConfig,
                    onExportBackup = viewModel::generateBackupJson,
                    onParseBackup = viewModel::parseBackup,
                    onImportBackup = viewModel::importBackup,
                    onRestoreDeviceBackup = viewModel::restoreDeviceBackup,
                    onExportAppBackup = viewModel::exportAppSettingsJson,
                    onParseAppBackup = viewModel::parseAppSettingsJson,
                    onImportAppBackup = viewModel::importAppSettings,
                    onShowToast = { msg, err ->
                      scope.launch {
                        lastToastIsError = err
                        snackbarHostState.showSnackbar(msg)
                      }
                    },
                  )
              }
            }
          }
        }
      }
    }
  }

  if (showSettings) {
    SettingsBottomSheet(
      prefs = uiState.prefs,
      isTesting = uiState.isTestingConnection,
      testResult = uiState.connectionTestResult,
      isTestingMqtt = uiState.isTestingMqtt,
      mqttTestResult = uiState.mqttTestResult,
      onDismiss = { showSettings = false },
      onConnectionModeChange = viewModel::setConnectionMode,
      onSaveHost = viewModel::saveEspHost,
      onTestConnection = viewModel::testConnection,
      onSaveMqttConfig = viewModel::saveMqttConfig,
      onTestMqttConnection = viewModel::testMqttConnection,
      onThemeChange = viewModel::setThemeMode,
      onLanguageChange = viewModel::setLanguage,
      onPollIntervalChange = viewModel::setPollInterval,
      onRelayMappingChange = viewModel::setRelayMappingMode,
      onHapticsChange = viewModel::setHapticsEnabled,
      isScanningLan = uiState.isScanningLan,
      discoveredDevices = uiState.discoveredDevices,
      lanScanCompletedEmpty = uiState.lanScanCompletedEmpty,
      onScanLan = viewModel::scanLanForEsp,
      onSelectDiscoveredEsp = viewModel::selectDiscoveredEsp,
      onAutoSwitchModeChange = viewModel::setAutoSwitchMode,
      onAlertOnHubDisconnectChange = viewModel::setAlertOnHubDisconnect,
      onBiometricLockChange = viewModel::setBiometricLockEnabled,
      onVoiceLanguageChange = viewModel::setVoiceLanguage,
      isCheckingUpdate = uiState.isCheckingUpdate,
      updateCheckStatus = uiState.updateCheckStatus,
      apkDownloadState = uiState.apkDownloadState,
      onSaveUpdateConfig = viewModel::saveUpdateConfig,
      onAutoCheckUpdatesChange = viewModel::setAutoCheckUpdates,
      onCheckForUpdates = { url -> viewModel.checkForUpdates(manual = true, overrideUrl = url) },
      onDownloadUpdate = { info ->
        viewModel.startUpdateDownload(info) { fallbackUrl ->
          openExternalUpdateUrl(context, fallbackUrl)
        }
      },
      onOpenDownloads = { openDownloadsScreen(context) },
      onOpenUpdateUrl = { url -> openExternalUpdateUrl(context, url) },
      onCopyUpdateUrl = { url ->
        clipboard.setText(AnnotatedString(url))
        scope.launch {
          lastToastIsError = false
          snackbarHostState.showSnackbar(s.update.linkCopiedToast)
        }
      },
    )
  }

  uiState.pendingUpdateDialog?.let { info ->
    val dlState = uiState.apkDownloadState
    AlertDialog(
      onDismissRequest = { viewModel.dismissUpdateDialog(skipThisVersion = false) },
      icon = {
        Icon(
          imageVector = Icons.Rounded.SystemUpdate,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
      },
      title = {
        Text("${s.update.updateAvailableTitle} (v${info.versionName})")
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          val notesText = info.releaseNotes.ifBlank { s.update.updateAvailableBanner }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(10.dp).heightIn(max = 180.dp).verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Text(
                text = s.update.whatsNewTitle,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = notesText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
          when (dlState) {
            is ApkDownloadState.Downloading -> {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val progressText =
                  if (dlState.totalBytes > 0L) {
                    String.format(
                      Locale.US,
                      "%d%% · %.1f / %.1f MB",
                      dlState.progressPercent,
                      dlState.downloadedBytes / 1_048_576f,
                      dlState.totalBytes / 1_048_576f,
                    )
                  } else {
                    s.update.downloadingText
                  }
                Text(
                  text = progressText,
                  fontFamily = JetBrainsMonoFontFamily,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
                if (dlState.totalBytes > 0L) {
                  LinearProgressIndicator(
                    progress = { dlState.progressPercent / 100f },
                    modifier = Modifier.fillMaxWidth(),
                  )
                } else {
                  LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
              }
            }
            is ApkDownloadState.Completed -> {
              Text(
                text = s.update.downloadCompleteText,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = LocalVoiceHubColors.current.ok,
              )
            }
            is ApkDownloadState.Failed -> {
              Text(
                text = dlState.reason,
                style = MaterialTheme.typography.bodySmall,
                color = LocalVoiceHubColors.current.badText,
              )
            }
            ApkDownloadState.Idle -> Unit
          }
        }
      },
      confirmButton = {
        when (dlState) {
          is ApkDownloadState.Downloading -> {
            TextButton(onClick = { viewModel.dismissUpdateDialog(skipThisVersion = false) }) {
              Text(s.update.laterBtn)
            }
          }
          is ApkDownloadState.Completed -> {
            Button(
              onClick = {
                openDownloadsScreen(context)
                viewModel.dismissUpdateDialog(skipThisVersion = false)
              },
              modifier = Modifier.testTag("dialog_open_downloads_button"),
            ) {
              Text(s.update.openDownloadsBtn)
            }
          }
          else -> {
            Button(
              onClick = {
                viewModel.startUpdateDownload(info) { fallbackUrl ->
                  openExternalUpdateUrl(context, fallbackUrl)
                  viewModel.dismissUpdateDialog(skipThisVersion = false)
                }
              },
              modifier = Modifier.testTag("dialog_download_update_button"),
            ) {
              Text(s.update.downloadUpdateBtn)
            }
          }
        }
      },
      dismissButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          TextButton(
            onClick = { viewModel.dismissUpdateDialog(skipThisVersion = true) },
            modifier = Modifier.testTag("dialog_skip_update_button"),
          ) {
            Text(s.update.skipVersionBtn)
          }
          if (dlState !is ApkDownloadState.Downloading) {
            TextButton(
              onClick = { viewModel.dismissUpdateDialog(skipThisVersion = false) },
              modifier = Modifier.testTag("dialog_later_update_button"),
            ) {
              Text(s.update.laterBtn)
            }
          }
        }
      },
    )
  }
}

private fun openDownloadsScreen(context: Context) {
  runCatching {
    val intent =
      Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(intent)
  }
}

private fun openExternalUpdateUrl(context: Context, url: String) {
  val trimmed = url.trim()
  if (!AppUpdateChecker.isSafeHttpUrl(trimmed)) return
  runCatching {
    val intent =
      Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(intent)
  }
}

@Composable
private fun ConnectionModeSwitcherPill(
  mode: ConnectionMode,
  localLabel: String,
  remoteLabel: String,
  onSelectMode: (ConnectionMode) -> Unit,
) {
  Surface(
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.padding(end = 2.dp),
  ) {
    Row(
      modifier = Modifier.padding(2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      ModePillItem(
        selected = mode == ConnectionMode.LOCAL,
        label = localLabel,
        icon = Icons.Rounded.Wifi,
        onClick = { onSelectMode(ConnectionMode.LOCAL) },
        testTag = "mode_switch_local",
      )
      ModePillItem(
        selected = mode == ConnectionMode.REMOTE,
        label = remoteLabel,
        icon = Icons.Rounded.Public,
        onClick = { onSelectMode(ConnectionMode.REMOTE) },
        testTag = "mode_switch_remote",
      )
    }
  }
}

@Composable
private fun ModePillItem(
  selected: Boolean,
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
  testTag: String,
) {
  val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
  val fg = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
  Row(
    modifier =
      Modifier
        .clip(CircleShape)
        .background(bg)
        .clickable(onClick = onClick)
        .padding(horizontal = 7.dp, vertical = 4.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = label,
      tint = fg,
      modifier = Modifier.size(12.dp),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      fontSize = 11.sp,
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      color = fg,
      maxLines = 1,
    )
  }
}
