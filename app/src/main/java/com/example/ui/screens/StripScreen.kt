package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ElectricMeter
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.AutoTimerRule
import com.example.data.model.CurrentProtectionConfig
import com.example.data.model.DeviceStateInference
import com.example.data.model.PowerAutomationRule
import com.example.data.model.StripConnectionMode
import com.example.data.model.StripLayoutMode
import com.example.data.model.StripRoom
import com.example.data.model.StripSchedule
import com.example.data.model.StripSubRoute
import com.example.data.model.VoltageProtectionConfig
import com.example.ui.components.RenameOutletDialog
import com.example.ui.components.performHaptic
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalVoiceHubColors
import com.example.ui.viewmodel.VoiceHubUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun StripScreen(
  uiState: VoiceHubUiState,
  isVisibleTab: Boolean,
  onToggleOutlet: (Int) -> Unit,
  onToggleMasterHub: () -> Unit,
  onRenameOutlet: (Int, String) -> Unit,
  onRefreshManual: () -> Unit,
  onFetchRaw: () -> Unit,
  onSelectConnectionMode: (StripConnectionMode) -> Unit,
  onRestartDirectServer: () -> Unit,
  onSelectLayoutMode: (StripLayoutMode) -> Unit,
  onNavigateSubRoute: (StripSubRoute) -> Unit,
  onSetStripName: (String) -> Unit,
  onSetDoubleTapGuard: (Boolean) -> Unit,
  onToggleLockedTarget: (Int) -> Unit,
  onSetKeepHubOutletOn: (Boolean) -> Unit,
  onToggleConfirmOffOutlet: (Int) -> Unit,
  onSetEnergyTariffAndCurrency: (Double, String) -> Unit,
  onSaveRoom: (StripRoom) -> Unit,
  onDeleteRoom: (String) -> Unit,
  onSetRoomOutlets: (StripRoom, Boolean) -> Unit,
  onSaveSchedule: (StripSchedule) -> Unit,
  onToggleSchedule: (String, Boolean) -> Unit,
  onDeleteSchedule: (String) -> Unit,
  onToggleSmartTimerHour: (Int, Int) -> Unit,
  onSetSmartTimerEnabled: (Int, Boolean) -> Unit,
  onSetSmartTimerAllHours: (Int, Boolean) -> Unit,
  onSaveAutoTimer: (AutoTimerRule) -> Unit,
  onSavePowerAutomation: (PowerAutomationRule) -> Unit,
  onTogglePowerAutomation: (String, Boolean) -> Unit,
  onDeletePowerAutomation: (String) -> Unit,
  onSaveVoltageProtection: (VoltageProtectionConfig) -> Unit,
  onSaveCurrentProtection: (CurrentProtectionConfig) -> Unit,
  onClearAlerts: () -> Unit,
  onShowToast: (String, Boolean) -> Unit,
) {
  val context = LocalContext.current
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  val clipboard = LocalClipboardManager.current
  val haptics = LocalHapticFeedback.current
  val hapticsEnabled = uiState.prefs.hapticsEnabled

  var hasNotifPermission by remember {
    mutableStateOf(
      Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED,
    )
  }
  var pendingDirectLanAfterNotif by remember { mutableStateOf(false) }
  val notifLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasNotifPermission = granted
      if (pendingDirectLanAfterNotif) {
        pendingDirectLanAfterNotif = false
        onSelectConnectionMode(StripConnectionMode.DIRECT_LAN)
      }
    }

  var renamingIndex by remember { mutableStateOf<Int?>(null) }
  var showRenameStripDialog by remember { mutableStateOf(false) }
  var showRenameAllOutletsDialog by remember { mutableStateOf(false) }
  var showAllOffConfirm by remember { mutableStateOf(false) }
  var confirmTurnOffOutletIdx by remember { mutableStateOf<Int?>(null) }
  var showDirectFailoverDialog by remember { mutableStateOf(false) }

  val subRoute = uiState.stripSubRoute
  BackHandler(enabled = isVisibleTab && subRoute != StripSubRoute.NONE) {
    val parent =
      when (subRoute) {
        StripSubRoute.SMART_TIMER,
        StripSubRoute.AUTO_TIMERS,
        StripSubRoute.VOLTAGE_PROT,
        StripSubRoute.CURRENT_PROT,
        StripSubRoute.SAFETY_LOCK,
        StripSubRoute.ENERGY,
        StripSubRoute.ROOMS,
        StripSubRoute.SCHEDULES,
        StripSubRoute.AUTOMATIONS,
        -> StripSubRoute.SETTINGS
        else -> StripSubRoute.NONE
      }
    onNavigateSubRoute(parent)
  }

  when (subRoute) {
    StripSubRoute.SETTINGS ->
      StripSettingsSubScreen(
        uiState = uiState,
        onBack = { onNavigateSubRoute(StripSubRoute.NONE) },
        onNavigate = onNavigateSubRoute,
        onRequestRenameStrip = { showRenameStripDialog = true },
        onRequestRenameOutlets = { showRenameAllOutletsDialog = true },
        onFetchRaw = onFetchRaw,
      )
    StripSubRoute.SAFETY_LOCK ->
      SafetyLockSubScreen(
        uiState = uiState,
        onBack = { onNavigateSubRoute(StripSubRoute.SETTINGS) },
        onSetDoubleTap = onSetDoubleTapGuard,
        onToggleLockedTarget = onToggleLockedTarget,
        onSetKeepHubOutletOn = onSetKeepHubOutletOn,
        onToggleConfirmOffOutlet = onToggleConfirmOffOutlet,
      )
    StripSubRoute.ENERGY ->
      EnergyConsumptionSubScreen(
        uiState = uiState,
        onBack = { onNavigateSubRoute(StripSubRoute.SETTINGS) },
        onSaveTariffAndCurrency = onSetEnergyTariffAndCurrency,
      )
    StripSubRoute.ROOMS ->
      RoomsSubScreen(
        uiState = uiState,
        onBack = { onNavigateSubRoute(StripSubRoute.SETTINGS) },
        onSaveRoom = onSaveRoom,
        onDeleteRoom = onDeleteRoom,
        onSetRoomOutlets = onSetRoomOutlets,
        onToggleOutlet = onToggleOutlet,
      )
    StripSubRoute.SCHEDULES ->
      SchedulesSubScreen(
        uiState = uiState,
        onBack = { onNavigateSubRoute(StripSubRoute.SETTINGS) },
        onSaveSchedule = onSaveSchedule,
        onToggleSchedule = onToggleSchedule,
        onDeleteSchedule = onDeleteSchedule,
      )
    StripSubRoute.SMART_TIMER ->
      SmartTimerSubScreen(
        uiState = uiState,
        onBack = { onNavigateSubRoute(StripSubRoute.SETTINGS) },
        onToggleHour = onToggleSmartTimerHour,
        onSetEnabled = onSetSmartTimerEnabled,
        onSetAllHours = onSetSmartTimerAllHours,
      )
    StripSubRoute.AUTO_TIMERS ->
      AutoTimersSubScreen(
        uiState = uiState,
        onBack = { onNavigateSubRoute(StripSubRoute.SETTINGS) },
        onSaveRule = onSaveAutoTimer,
      )
    StripSubRoute.AUTOMATIONS ->
      PowerAutomationsSubScreen(
        uiState = uiState,
        onBack = { onNavigateSubRoute(StripSubRoute.SETTINGS) },
        onSaveRule = onSavePowerAutomation,
        onToggleRule = onTogglePowerAutomation,
        onDeleteRule = onDeletePowerAutomation,
      )
    StripSubRoute.VOLTAGE_PROT ->
      VoltageProtectionSubScreen(
        uiState = uiState,
        onBack = { onNavigateSubRoute(StripSubRoute.SETTINGS) },
        onSave = onSaveVoltageProtection,
      )
    StripSubRoute.CURRENT_PROT ->
      CurrentProtectionSubScreen(
        uiState = uiState,
        onBack = { onNavigateSubRoute(StripSubRoute.SETTINGS) },
        onSave = onSaveCurrentProtection,
      )
    StripSubRoute.ALERTS ->
      AlertsSubScreen(
        uiState = uiState,
        needsNotificationPermission = !hasNotifPermission,
        onRequestNotificationPermission = {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        },
        onClearAlerts = onClearAlerts,
        onBack = { onNavigateSubRoute(StripSubRoute.NONE) },
      )
    StripSubRoute.NONE ->
      StripMainDashboard(
        uiState = uiState,
        isVisibleTab = isVisibleTab,
        onSelectConnectionMode = { mode ->
          if (mode == StripConnectionMode.DIRECT_LAN &&
            !hasNotifPermission &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
          ) {
            pendingDirectLanAfterNotif = true
            val launched = runCatching { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }.isSuccess
            if (!launched) {
              pendingDirectLanAfterNotif = false
              onSelectConnectionMode(mode)
            }
          } else {
            onSelectConnectionMode(mode)
          }
        },
        onOpenDirectGuide = { showDirectFailoverDialog = true },
        onNavigateSubRoute = onNavigateSubRoute,
        onToggleOutlet = onToggleOutlet,
        onRequestOutletTurnOffConfirm = { idx -> confirmTurnOffOutletIdx = idx },
        onRequestRenameOutlet = { idx -> renamingIndex = idx },
        onRequestMasterOffConfirm = { showAllOffConfirm = true },
        onToggleMasterHub = onToggleMasterHub,
        onRefreshManual = {
          performHaptic(haptics, hapticsEnabled)
          onRefreshManual()
        },
        onShowToast = onShowToast,
      )
  }

  if (showDirectFailoverDialog) {
    StripDirectFailoverDialog(
      directState = uiState.directStripState,
      espHostIp = uiState.prefs.espHost,
      onDismiss = { showDirectFailoverDialog = false },
      onCopyIp = { ip ->
        clipboard.setText(AnnotatedString(ip))
        onShowToast("${s.strip.stripDirectIpCopied}: $ip", false)
      },
      onRestartServer = onRestartDirectServer,
      onOpenWifiSettings = {
        runCatching {
          context.startActivity(
            Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
          )
        }
      },
    )
  }

  renamingIndex?.let { idx ->
    RenameOutletDialog(
      outletIndex = idx,
      currentName = uiState.prefs.outletNames[idx].orEmpty(),
      onDismiss = { renamingIndex = null },
      onConfirm = { newName ->
        onRenameOutlet(idx, newName)
        renamingIndex = null
      },
    )
  }

  if (showRenameStripDialog) {
    var draft by remember(uiState.stripConfig.stripName) { mutableStateOf(uiState.stripConfig.stripName) }
    AlertDialog(
      onDismissRequest = { showRenameStripDialog = false },
      title = { Text(s.strip.stripRenameStripTitle) },
      text = {
        OutlinedTextField(
          value = draft,
          onValueChange = { draft = it },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(onClick = {
          onSetStripName(draft)
          showRenameStripDialog = false
        }) { Text(s.save) }
      },
      dismissButton = {
        TextButton(onClick = { showRenameStripDialog = false }) { Text(s.cancel) }
      },
    )
  }

  if (showRenameAllOutletsDialog) {
    val drafts = remember(uiState.prefs.outletNames) {
      mutableStateListOf<String>().apply {
        for (i in 0..3) add(uiState.prefs.outletNames[i].orEmpty())
      }
    }
    AlertDialog(
      onDismissRequest = { showRenameAllOutletsDialog = false },
      title = { Text(s.strip.stripRenameOutletsTitle) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          for (i in 0..3) {
            OutlinedTextField(
              value = drafts[i],
              onValueChange = { drafts[i] = it },
              label = { Text("${s.outletDefaultPrefix} ${i + 1}") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      },
      confirmButton = {
        Button(onClick = {
          for (i in 0..3) onRenameOutlet(i, drafts[i])
          showRenameAllOutletsDialog = false
        }) { Text(s.save) }
      },
      dismissButton = {
        TextButton(onClick = { showRenameAllOutletsDialog = false }) { Text(s.cancel) }
      },
    )
  }

  if (showAllOffConfirm) {
    AlertDialog(
      onDismissRequest = { showAllOffConfirm = false },
      title = { Text(s.stripAllOffConfirmTitle) },
      text = { Text(s.stripAllOffConfirmBody) },
      confirmButton = {
        Button(
          onClick = {
            showAllOffConfirm = false
            onToggleMasterHub()
          },
          colors = ButtonDefaults.buttonColors(containerColor = ext.bad, contentColor = Color.White),
          modifier = Modifier.testTag("strip_screen_confirm_all_off"),
        ) {
          Text(s.stripAllOffConfirmYes, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { showAllOffConfirm = false }) { Text(s.cancel) }
      },
    )
  }

  confirmTurnOffOutletIdx?.let { idx ->
    val outletName = uiState.prefs.outletNames[idx] ?: "${s.outletDefaultPrefix} ${idx + 1}"
    AlertDialog(
      onDismissRequest = { confirmTurnOffOutletIdx = null },
      icon = {
        Icon(
          Icons.Rounded.WarningAmber,
          contentDescription = null,
          tint = ext.bad,
        )
      },
      title = { Text(String.format(s.strip.outletTurnOffConfirmTitle, outletName)) },
      text = { Text(String.format(s.strip.outletTurnOffConfirmBody, outletName)) },
      confirmButton = {
        Button(
          onClick = {
            confirmTurnOffOutletIdx = null
            onToggleOutlet(idx)
          },
          colors = ButtonDefaults.buttonColors(containerColor = ext.bad, contentColor = Color.White),
          modifier = Modifier.testTag("strip_confirm_outlet_turn_off_$idx"),
        ) {
          Text(s.strip.outletTurnOffConfirmYes, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmTurnOffOutletIdx = null }) { Text(s.cancel) }
      },
    )
  }
}

@Composable
private fun StripMainDashboard(
  uiState: VoiceHubUiState,
  isVisibleTab: Boolean,
  onSelectConnectionMode: (StripConnectionMode) -> Unit,
  onOpenDirectGuide: () -> Unit,
  onNavigateSubRoute: (StripSubRoute) -> Unit,
  onToggleOutlet: (Int) -> Unit,
  onRequestOutletTurnOffConfirm: (Int) -> Unit,
  onRequestRenameOutlet: (Int) -> Unit,
  onRequestMasterOffConfirm: () -> Unit,
  onToggleMasterHub: () -> Unit,
  onRefreshManual: () -> Unit,
  onShowToast: (String, Boolean) -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  val haptics = LocalHapticFeedback.current
  val hapticsEnabled = uiState.prefs.hapticsEnabled

  var searchQuery by remember { mutableStateOf("") }
  var armedOutletIdx by remember { mutableStateOf<Int?>(null) }

  LaunchedEffect(armedOutletIdx) {
    if (armedOutletIdx != null) {
      delay(2500L)
      armedOutletIdx = null
    }
  }

  val strip = uiState.activeStripStatus
  val isDirect = uiState.isDirectStripMode
  val isConnected =
    if (isDirect) uiState.directStripState.isConnected && strip?.on == true
    else strip?.on == true
  val isStale = isConnected && !isDirect && (strip?.age ?: -1L) > 30L
  val volts = strip?.v ?: 0f
  val totalWatts = strip?.o?.sumOf { it.w.toDouble() }?.toFloat() ?: 0f
  val totalWh = strip?.o?.sumOf { it.wh } ?: 0L
  val activeCount = strip?.o?.count { it.isOn } ?: 0
  val maxTempC = strip?.o?.maxOfOrNull { it.t } ?: 0

  val todayKey = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
  val todayKwh =
    remember(uiState.stripConfig.dailyEnergyHistory, totalWh, todayKey) {
      uiState.stripConfig.dailyEnergyHistory.firstOrNull { it.dateKey == todayKey }?.totalKwh
        ?: (totalWh / 1000.0)
    }

  val unreadAlerts = remember(uiState.stripConfig.alerts) { uiState.stripConfig.alerts.count { it.unread } }
  val lockedSet = remember(uiState.stripConfig.lockedTargets) { uiState.stripConfig.lockedTargets.toSet() }

  val pulseAlpha =
    if (isVisibleTab && isConnected && !isStale) {
      val transition = rememberInfiniteTransition(label = "strip_live_pulse")
      val alpha by
        transition.animateFloat(
          initialValue = 1f,
          targetValue = 0.25f,
          animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
          label = "strip_pulse_alpha",
        )
      alpha
    } else {
      1f
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // 1. Compact Header Bar
    item(key = "strip_header", contentType = "header") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = s.strip.stripLiveDrawEyebrow,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = uiState.stripConfig.stripName.ifBlank { s.powerStripTitle },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Box {
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              modifier =
                Modifier
                  .minimumInteractiveComponentSize()
                  .size(48.dp)
                  .clip(CircleShape)
                  .clickable { onNavigateSubRoute(StripSubRoute.ALERTS) }
                  .testTag("strip_alerts_button"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Notifications, contentDescription = s.strip.alertsTitle, modifier = Modifier.size(20.dp))
              }
            }
            if (unreadAlerts > 0) {
              Box(
                modifier =
                  Modifier
                    .align(Alignment.TopEnd)
                    .size(16.dp)
                    .background(ext.bad, CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = unreadAlerts.coerceAtMost(9).toString(),
                  color = Color.White,
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }

          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier =
              Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .clip(CircleShape)
                .clickable { onNavigateSubRoute(StripSubRoute.SETTINGS) }
                .testTag("strip_settings_button"),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(Icons.Rounded.Settings, contentDescription = s.strip.stripToolsTitle, modifier = Modifier.size(20.dp))
            }
          }
        }
      }
    }

    // 2. Slim Mode Switcher (ESP32 Hub vs Direct LAN)
    item(key = "strip_mode_switcher", contentType = "mode_switcher") {
      StripCompactModeBar(
        connectionMode = uiState.stripConfig.connectionMode,
        directState = uiState.directStripState,
        onSelectMode = onSelectConnectionMode,
        onOpenDirectGuide = onOpenDirectGuide,
      )
    }

    // 3. Compact Live Telemetry Banner with Animated Power Glow Line
    item(key = "strip_hero", contentType = "hero") {
      StripCompactHeroCard(
        isConnected = isConnected,
        isDirectMode = isDirect,
        isStale = isStale,
        isAnimated = isVisibleTab,
        totalWatts = totalWatts,
        volts = volts,
        maxTempC = maxTempC,
        todayKwh = todayKwh,
        activeCount = activeCount,
        pulseAlpha = pulseAlpha,
        onStatusBadgeClick = if (isDirect) onOpenDirectGuide else null,
      )
    }

    // 4. Primary 2x2 Strip Controls (Front and center without scrolling!)
    item(key = "strip_panel_grid", contentType = "strip_panel") {
      val handleOutletTap: (Int) -> Unit = { idx ->
        val currentlyOn = strip?.o?.getOrNull(idx)?.isOn == true
        val requiresConfirmOff =
          currentlyOn && (
            idx in uiState.stripConfig.confirmOffOutlets ||
              DeviceStateInference.isPcStripOutlet(
                outletIndex = idx,
                outletNames = uiState.prefs.outletNames,
                commands = uiState.commands,
                resolvedSlots = uiState.resolvedSlots,
              )
          )
        if (idx in lockedSet) {
          performHaptic(haptics, hapticsEnabled, heavy = true)
          onShowToast(s.strip.stripLockBlockedMsg, true)
        } else if (requiresConfirmOff) {
          armedOutletIdx = null
          performHaptic(haptics, hapticsEnabled, heavy = true)
          onRequestOutletTurnOffConfirm(idx)
        } else if (uiState.stripConfig.doubleTapGuard && armedOutletIdx != idx) {
          performHaptic(haptics, hapticsEnabled)
          armedOutletIdx = idx
        } else {
          armedOutletIdx = null
          performHaptic(haptics, hapticsEnabled)
          onToggleOutlet(idx)
        }
      }

      val handleMasterTap: () -> Unit = {
        if (-1 in lockedSet) {
          performHaptic(haptics, hapticsEnabled, heavy = true)
          onShowToast(s.strip.stripLockBlockedMsg, true)
        } else {
          performHaptic(haptics, hapticsEnabled, heavy = true)
          if (activeCount > 0) {
            onRequestMasterOffConfirm()
          } else {
            onToggleMasterHub()
          }
        }
      }

      Strip2x2GridPanel(
        stripName = uiState.stripConfig.stripName,
        strip = strip,
        isConnected = isConnected,
        outletNames = uiState.prefs.outletNames,
        rooms = uiState.stripConfig.rooms,
        lockedTargets = lockedSet,
        confirmArmIndex = armedOutletIdx,
        searchQuery = searchQuery,
        onOutletTap = handleOutletTap,
        onOutletLongPress = { idx ->
          performHaptic(haptics, hapticsEnabled, heavy = true)
          onRequestRenameOutlet(idx)
        },
        onMasterTap = handleMasterTap,
        onRefreshClick = onRefreshManual,
      )
    }

    // 5. Compact Quick Shortcuts (Rooms, Energy, Schedules, Automations)
    item(key = "strip_quick_tools", contentType = "quick_tools") {
      val shortcuts =
        listOf(
          Triple(StripSubRoute.ROOMS, Icons.Rounded.MeetingRoom, s.strip.stripQuickRooms),
          Triple(StripSubRoute.ENERGY, Icons.Rounded.ElectricMeter, s.strip.stripQuickConsumption),
          Triple(StripSubRoute.SCHEDULES, Icons.Rounded.CalendarMonth, s.strip.stripQuickSchedules),
          Triple(StripSubRoute.AUTOMATIONS, Icons.Rounded.Tune, s.strip.stripQuickAutomations),
        )
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().testTag("strip_quick_shortcuts"),
      ) {
        items(shortcuts.size, key = { shortcuts[it].first.name }) { i ->
          val (route, icon, label) = shortcuts[i]
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier =
              Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { onNavigateSubRoute(route) }
                .testTag("strip_shortcut_${route.name.lowercase()}"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Surface(
                shape = CircleShape,
                color = ext.chip,
                modifier = Modifier.size(26.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                  )
                }
              }
              Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
              )
            }
          }
        }
      }
    }

    // 6. Compact Search Outlets / Rooms Field
    item(key = "strip_search", contentType = "search_row") {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        placeholder = {
          Text(
            s.strip.stripSearchPlaceholder,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon = {
          if (searchQuery.isNotEmpty()) {
            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(34.dp)) {
              Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
            }
          }
        },
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
          ),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("strip_search_input"),
      )
    }
  }
}
