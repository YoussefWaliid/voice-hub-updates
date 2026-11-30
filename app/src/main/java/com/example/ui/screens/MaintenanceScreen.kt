package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import com.example.ui.util.BiometricAuthHelper
import com.example.ui.util.findFragmentActivity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ALLOWED_IR_PINS
import com.example.data.model.BackupPayload
import com.example.data.model.FullAppBackupPayload
import com.example.data.model.IrSignal
import com.example.data.model.LogLevel
import com.example.ui.theme.AppStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalVoiceHubColors
import com.example.ui.theme.TerminalErr
import com.example.ui.theme.TerminalOk
import com.example.ui.theme.TerminalProc
import com.example.ui.theme.TerminalSys
import com.example.ui.theme.TerminalText
import com.example.ui.theme.TerminalTimestamp
import com.example.ui.theme.TerminalWake
import com.example.ui.viewmodel.MaintSubTab
import com.example.ui.viewmodel.VoiceHubUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun MaintSubTab.localizedLabel(s: AppStrings): String =
  when (this) {
    MaintSubTab.LOG -> s.subLog
    MaintSubTab.DEVICE -> s.subDevice
    MaintSubTab.IR -> s.subIr
    MaintSubTab.MIC -> s.subMic
    MaintSubTab.BACKUP -> s.subBackup
  }

private fun LogLevel.localizedLabel(s: AppStrings): String =
  when (this) {
    LogLevel.ALL -> s.filterAll
    LogLevel.ERR -> s.filterErrors
    LogLevel.OK -> s.filterSuccess
    LogLevel.WAKE -> s.filterWake
    else -> label
  }

@Composable
fun MaintenanceScreen(
  uiState: VoiceHubUiState,
  onSelectSubTab: (MaintSubTab) -> Unit,
  // Log
  onToggleLogPaused: () -> Unit,
  onSetLogAutoScroll: (Boolean) -> Unit,
  onLogSearchChange: (String) -> Unit,
  onLogFilterChange: (LogLevel) -> Unit,
  onClearLog: () -> Unit,
  onSendSay: (String) -> Unit,
  logTextForExport: () -> String,
  // Device
  onSyncTime: () -> Unit,
  onRebootDevice: () -> Unit,
  // IR
  onStartIrLearn: () -> Unit,
  onTestPendingIr: (Int, Int) -> Unit,
  onSaveCapturedIr: (String, Int, Int, () -> Unit) -> Unit,
  onSendIrSignal: (Int) -> Unit,
  onRenameIrSignal: (IrSignal, String) -> Unit,
  onDeleteIrSignal: (IrSignal) -> Unit,
  onSaveIrPins: (Int, Int) -> Unit,
  // Mic & Clap
  onSaveMicConfig: (Int, Int) -> Unit,
  onSaveClapConfig: (Boolean, Int, Int, Int, Int) -> Unit,
  // Backup
  onExportBackup: suspend () -> Result<String>,
  onParseBackup: suspend (String) -> Result<BackupPayload>,
  onImportBackup: (BackupPayload, Boolean) -> Unit,
  onRestoreDeviceBackup: () -> Unit,
  onExportAppBackup: suspend () -> Result<String>,
  onParseAppBackup: (String) -> Result<FullAppBackupPayload>,
  onImportAppBackup: (FullAppBackupPayload) -> Unit,
  onShowToast: (String, Boolean) -> Unit,
) {
  val s = LocalAppStrings.current

  Column(modifier = Modifier.fillMaxSize()) {
    // Scrollable Sub-Tabs Pill Bar
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 12.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      MaintSubTab.entries.forEach { subTab ->
        FilterChip(
          selected = uiState.activeMaintSubTab == subTab,
          onClick = { onSelectSubTab(subTab) },
          label = { Text(subTab.localizedLabel(s), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium) },
          modifier = Modifier.testTag("maint_subtab_${subTab.name.lowercase()}"),
        )
      }
    }

    if (uiState.isRemoteMode) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = LocalVoiceHubColors.current.chip,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
      ) {
        Text(
          text = s.remoteToolsNotice,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
      }
    }

    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
      when (uiState.activeMaintSubTab) {
        MaintSubTab.LOG ->
          SerialMonitorSubScreen(
            uiState = uiState,
            onTogglePaused = onToggleLogPaused,
            onSetAutoScroll = onSetLogAutoScroll,
            onSearchChange = onLogSearchChange,
            onFilterChange = onLogFilterChange,
            onClearLog = onClearLog,
            onSendSay = onSendSay,
            logTextForExport = logTextForExport,
            onShowToast = onShowToast,
          )
        MaintSubTab.DEVICE ->
          DeviceSubScreen(
            uiState = uiState,
            onSyncTime = onSyncTime,
            onRebootDevice = onRebootDevice,
          )
        MaintSubTab.IR ->
          IrSubScreen(
            uiState = uiState,
            onStartLearn = onStartIrLearn,
            onTestPending = onTestPendingIr,
            onSaveCaptured = onSaveCapturedIr,
            onSendSignal = onSendIrSignal,
            onRenameSignal = onRenameIrSignal,
            onDeleteSignal = onDeleteIrSignal,
            onSavePins = onSaveIrPins,
          )
        MaintSubTab.MIC ->
          MicSubScreen(
            uiState = uiState,
            onSaveMicConfig = onSaveMicConfig,
            onSaveClapConfig = onSaveClapConfig,
          )
        MaintSubTab.BACKUP ->
          BackupSubScreen(
            uiState = uiState,
            onExportBackup = onExportBackup,
            onParseBackup = onParseBackup,
            onImportBackup = onImportBackup,
            onRestoreDeviceBackup = onRestoreDeviceBackup,
            onExportAppBackup = onExportAppBackup,
            onParseAppBackup = onParseAppBackup,
            onImportAppBackup = onImportAppBackup,
            onShowToast = onShowToast,
          )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SerialMonitorSubScreen(
  uiState: VoiceHubUiState,
  onTogglePaused: () -> Unit,
  onSetAutoScroll: (Boolean) -> Unit,
  onSearchChange: (String) -> Unit,
  onFilterChange: (LogLevel) -> Unit,
  onClearLog: () -> Unit,
  onSendSay: (String) -> Unit,
  logTextForExport: () -> String,
  onShowToast: (String, Boolean) -> Unit,
) {
  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current
  val clipboard = LocalClipboardManager.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val listState = rememberLazyListState()
  var sayText by remember { mutableStateOf("") }

  val saveLogLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
      if (uri != null) {
        scope.launch {
          runCatching {
            withContext(Dispatchers.IO) {
              context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(logTextForExport().toByteArray(Charsets.UTF_8))
              }
            }
          }.onSuccess { onShowToast("Serial log saved", false) }
            .onFailure { onShowToast("Failed to save log", true) }
        }
      }
    }

  val filteredLogs =
    remember(uiState.logEntries, uiState.logFilterLevel, uiState.logSearchQuery) {
      val q = uiState.logSearchQuery.trim().lowercase()
      uiState.logEntries.filter { entry ->
        val levelMatch =
          uiState.logFilterLevel == LogLevel.ALL || entry.level == uiState.logFilterLevel
        val queryMatch =
          q.isEmpty() ||
            entry.message.lowercase().contains(q) ||
            entry.time.lowercase().contains(q)
        levelMatch && queryMatch
      }
    }

  LaunchedEffect(filteredLogs.size, uiState.logAutoScroll) {
    if (uiState.logAutoScroll && filteredLogs.isNotEmpty()) {
      listState.animateScrollToItem(filteredLogs.lastIndex)
    }
  }

  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 2.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Controls Toolbar
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
      Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          OutlinedButton(
            onClick = onTogglePaused,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.height(36.dp).testTag("log_pause_button"),
          ) {
            Icon(
              if (uiState.logPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
              contentDescription = null,
              modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(if (uiState.logPaused) s.resume else s.pause, style = MaterialTheme.typography.labelMedium)
          }
          OutlinedButton(
            onClick = onClearLog,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.height(36.dp).testTag("log_clear_button"),
          ) {
            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(s.clear, style = MaterialTheme.typography.labelMedium)
          }
          OutlinedButton(
            onClick = {
              clipboard.setText(AnnotatedString(logTextForExport()))
              onShowToast("Log copied to clipboard", false)
            },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.height(36.dp).testTag("log_copy_button"),
          ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(s.copy, style = MaterialTheme.typography.labelMedium)
          }
          OutlinedButton(
            onClick = { saveLogLauncher.launch("serial-log.txt") },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            modifier = Modifier.height(36.dp).testTag("log_download_button"),
          ) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text(s.exportBtn, style = MaterialTheme.typography.labelMedium)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = uiState.logSearchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(s.filterLogPlaceholder, style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f).testTag("log_search_input"),
          )
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              s.autoScroll,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Switch(
              checked = uiState.logAutoScroll,
              onCheckedChange = onSetAutoScroll,
              modifier = Modifier.testTag("log_autoscroll_switch"),
            )
          }
        }

        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf(LogLevel.ALL, LogLevel.ERR, LogLevel.OK, LogLevel.WAKE).forEach { lvl ->
            FilterChip(
              selected = uiState.logFilterLevel == lvl,
              onClick = { onFilterChange(lvl) },
              label = { Text(lvl.localizedLabel(s), style = MaterialTheme.typography.labelSmall) },
              modifier = Modifier.testTag("log_filter_${lvl.name.lowercase()}"),
            )
          }
        }
      }
    }

    // Dark Terminal Box
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = ext.terminalBg,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.weight(1f).fillMaxWidth(),
    ) {
      if (filteredLogs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            text = s.waitingSerialOutput,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            color = TerminalTimestamp,
          )
        }
      } else {
        LazyColumn(
          state = listState,
          contentPadding = PaddingValues(10.dp),
          verticalArrangement = Arrangement.spacedBy(3.dp),
          modifier = Modifier.fillMaxSize().testTag("serial_terminal_list"),
        ) {
          items(filteredLogs, key = { it.id }) { entry ->
            val msgColor =
              when (entry.level) {
                LogLevel.ERR -> TerminalErr
                LogLevel.OK -> TerminalOk
                LogLevel.WAKE -> TerminalWake
                LogLevel.PROC -> TerminalProc
                LogLevel.SYS -> TerminalSys
                LogLevel.ALL -> TerminalText
              }
            Text(
              text =
                buildAnnotatedString {
                  withStyle(SpanStyle(color = TerminalTimestamp)) {
                    append(entry.time)
                    append("  ")
                  }
                  withStyle(SpanStyle(color = msgColor)) {
                    append(entry.message)
                  }
                },
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 11.5.sp,
              lineHeight = 16.sp,
            )
          }
        }
      }
    }

    // Inline Command Tester
    Row(
      modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = sayText,
        onValueChange = { sayText = it },
        placeholder = { Text(s.testSayPlaceholder, style = MaterialTheme.typography.bodyMedium) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions =
          KeyboardActions(
            onSend = {
              if (sayText.isNotBlank()) {
                onSendSay(sayText)
                sayText = ""
              }
            },
          ),
        modifier = Modifier.weight(1f).testTag("log_say_input"),
      )
      Button(
        onClick = {
          if (sayText.isNotBlank()) {
            onSendSay(sayText)
            sayText = ""
          }
        },
        enabled = sayText.isNotBlank(),
        modifier = Modifier.height(48.dp).testTag("log_say_send"),
      ) {
        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send test command", modifier = Modifier.size(18.dp))
      }
    }
  }
}

@Composable
private fun DeviceSubScreen(
  uiState: VoiceHubUiState,
  onSyncTime: () -> Unit,
  onRebootDevice: () -> Unit,
) {
  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current
  val context = LocalContext.current
  var showRebootConfirm by remember { mutableStateOf(false) }
  val info = uiState.deviceInfo

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(s.hardwareStatusTitle, style = MaterialTheme.typography.titleMedium)

        if (info == null) {
          Text(
            s.hardwareOfflineMsg,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          val wifiQuality =
            when {
              info.rssi > -60 -> "Excellent"
              info.rssi > -70 -> "Good"
              info.rssi > -80 -> "Fair"
              else -> "Weak"
            }
          val timeValue =
            (if (info.sync == 0) "⚠ " else "") +
              (info.now.takeIf { it.length >= 12 }?.substring(11) ?: info.now.ifEmpty { s.notSynced })

          val chips =
            buildList {
              add(s.ipAddressLabel to info.ip)
              add(s.wifiSignalLabel to "${info.rssi} dBm · $wifiQuality")
              add(s.freeRamLabel to "${(info.heap / 1024)} KB")
              if (info.maxblk > 0) {
                add(s.v63.maxHeapBlockLabel to "${(info.maxblk / 1024)} KB")
              }
              add(s.psramLabel to String.format(Locale.US, "%.1f MB", info.psram / 1024.0 / 1024.0))
              add(s.uptimeLabel to formatUptime(info.up))
              add(s.wakeWordLabel to info.wake)
              add(s.deviceTimeLabel to timeValue)
              if (info.vs.isNotBlank()) {
                val stageText =
                  if (info.vs != "idle" && info.vsage > 0L) "${info.vs} (${info.vsage / 1000L}s)"
                  else info.vs
                add(s.v63.voiceStageLabel to stageText)
              }
              if (info.whit > 0L || info.wlim > 0L || info.wshort > 0L || info.vs.isNotBlank()) {
                add(s.v63.wakeStatsLabel to "${info.whit} / ${info.wlim} / ${info.wshort}")
              }
            }

          chips.chunked(2).forEach { pair ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              pair.forEach { (label, value) ->
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = ext.chip,
                  modifier = Modifier.weight(1f),
                ) {
                  Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                      text = label,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                      text = value,
                      fontFamily = JetBrainsMonoFontFamily,
                      fontWeight = FontWeight.Bold,
                      fontSize = 12.5.sp,
                    )
                  }
                }
              }
              if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
          }

          if (info.sync == 0) {
            OutlinedButton(
              onClick = onSyncTime,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(s.syncTimeBtn)
            }
          }
        }
      }
    }

    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(s.deviceToolsTitle, style = MaterialTheme.typography.titleMedium)
        Button(
          onClick = { showRebootConfirm = true },
          colors = ButtonDefaults.buttonColors(containerColor = ext.bad, contentColor = Color.White),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().height(44.dp).testTag("device_reboot_button"),
        ) {
          Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(s.rebootBtn, fontWeight = FontWeight.SemiBold)
        }
      }
    }
  }

  if (showRebootConfirm) {
    AlertDialog(
      onDismissRequest = { showRebootConfirm = false },
      title = { Text(s.rebootConfirmTitle) },
      text = { Text(s.rebootConfirmBody) },
      confirmButton = {
        Button(
          onClick = {
            showRebootConfirm = false
            if (uiState.prefs.biometricLockEnabled) {
              val act = context.findFragmentActivity()
              if (act != null && BiometricAuthHelper.canAuthenticate(act)) {
                BiometricAuthHelper.authenticate(
                  activity = act,
                  title = s.smart.biometricAuthPromptTitle,
                  subtitle = s.rebootConfirmTitle,
                  onSuccess = { onRebootDevice() },
                  onFailure = { err ->
                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                  },
                )
              } else {
                onRebootDevice()
              }
            } else {
              onRebootDevice()
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = ext.bad, contentColor = Color.White),
        ) {
          Text(s.rebootBtn)
        }
      },
      dismissButton = {
        TextButton(onClick = { showRebootConfirm = false }) { Text(s.cancel) }
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IrSubScreen(
  uiState: VoiceHubUiState,
  onStartLearn: () -> Unit,
  onTestPending: (Int, Int) -> Unit,
  onSaveCaptured: (String, Int, Int, () -> Unit) -> Unit,
  onSendSignal: (Int) -> Unit,
  onRenameSignal: (IrSignal, String) -> Unit,
  onDeleteSignal: (IrSignal) -> Unit,
  onSavePins: (Int, Int) -> Unit,
) {
  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current
  var irSearch by remember { mutableStateOf("") }
  var newIrName by remember { mutableStateOf("") }
  var selectedKhz by remember { mutableIntStateOf(38) }
  var selectedRep by remember { mutableIntStateOf(1) }

  var txPin by remember(uiState.irPins.tx) { mutableIntStateOf(uiState.irPins.tx) }
  var rxPin by remember(uiState.irPins.rx) { mutableIntStateOf(uiState.irPins.rx) }
  var txExpanded by remember { mutableStateOf(false) }
  var rxExpanded by remember { mutableStateOf(false) }

  var renamingSignal by remember { mutableStateOf<IrSignal?>(null) }
  var deletingSignal by remember { mutableStateOf<IrSignal?>(null) }

  val learnState = uiState.irLearnStatus.state

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Learn IR Card
    item {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(s.learnIrTitle, style = MaterialTheme.typography.titleMedium)
          Button(
            onClick = onStartLearn,
            enabled = learnState != "waiting",
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().height(44.dp).testTag("ir_learn_button"),
          ) {
            Icon(Icons.Rounded.SettingsRemote, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              if (learnState == "waiting") "${s.listeningIr} (${uiState.irLearnSecondsLeft}s)..."
              else s.startLearning,
            )
          }

          val statusMsg =
            when (learnState) {
              "waiting" -> "${s.irPointRemote} (${uiState.irLearnSecondsLeft}s)"
              "captured" -> "${uiState.irLearnStatus.len} ${s.pulsesWord} — ${s.irCapturedMsg}"
              "timeout" -> s.irTimeoutMsg
              else -> ""
            }
          if (statusMsg.isNotEmpty()) {
            Text(
              text = statusMsg,
              style = MaterialTheme.typography.bodyMedium,
              color =
                if (learnState == "captured") ext.ok
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          AnimatedVisibility(visible = learnState == "captured") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = newIrName,
                onValueChange = { newIrName = it },
                label = { Text(s.signalNameLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("ir_new_name_input"),
              )
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(38, 36, 40, 56).forEach { khz ->
                  FilterChip(
                    selected = selectedKhz == khz,
                    onClick = { selectedKhz = khz },
                    label = { Text("$khz kHz", style = MaterialTheme.typography.labelSmall) },
                  )
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1 to "1x", 2 to "2x", 3 to "3x").forEach { (rep, label) ->
                  FilterChip(
                    selected = selectedRep == rep,
                    onClick = { selectedRep = rep },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                  )
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = { onTestPending(selectedKhz, selectedRep) },
                  modifier = Modifier.weight(1f).height(42.dp),
                ) {
                  Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(s.testBtn)
                }
                Button(
                  onClick = {
                    onSaveCaptured(newIrName, selectedKhz, selectedRep) { newIrName = "" }
                  },
                  modifier = Modifier.weight(1f).height(42.dp),
                ) {
                  Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text(s.save)
                }
              }
            }
          }
        }
      }
    }

    // Saved Signals Card
    item {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(s.savedIrTitle, style = MaterialTheme.typography.titleMedium)
            Surface(shape = CircleShape, color = ext.chip) {
              Text(
                text = "${uiState.irSignals.size}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
          }

          if (uiState.irSignals.size >= 4) {
            OutlinedTextField(
              value = irSearch,
              onValueChange = { irSearch = it },
              placeholder = { Text(s.searchSignalsPlaceholder) },
              leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }

          val filtered =
            uiState.irSignals.filter {
              irSearch.isBlank() || it.name.contains(irSearch.trim(), ignoreCase = true)
            }

          if (filtered.isEmpty()) {
            Text(
              text = if (uiState.irSignals.isEmpty()) s.noIrSaved else s.noMatchingSignals,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            filtered.forEach { sig ->
              val usageCount =
                uiState.commands.count { cmd ->
                  cmd.steps.any { it.type.equals("ir", true) && it.`val` == sig.id.toString() }
                }
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(10.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(sig.name, style = MaterialTheme.typography.titleSmall)
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                      "${sig.len} ${s.pulsesWord} · ${sig.khz} kHz × ${sig.rep}",
                      fontFamily = JetBrainsMonoFontFamily,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (usageCount > 0) {
                      Text(
                        "$usageCount cmd",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                      )
                    }
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                      onClick = { onSendSignal(sig.id) },
                      colors = ButtonDefaults.buttonColors(containerColor = ext.ok, contentColor = Color.White),
                      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                      modifier = Modifier.weight(1f).height(38.dp),
                    ) {
                      Icon(Icons.Rounded.PlayArrow, contentDescription = s.sendBtn, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(4.dp))
                      Text(s.sendBtn, style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                      onClick = { renamingSignal = sig },
                      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                      modifier = Modifier.weight(1f).height(38.dp),
                    ) {
                      Icon(Icons.Rounded.Edit, contentDescription = s.renameIrTitle, modifier = Modifier.size(15.dp))
                    }
                    OutlinedButton(
                      onClick = { deletingSignal = sig },
                      border = BorderStroke(1.dp, ext.bad),
                      colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.bad),
                      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                      modifier = Modifier.height(38.dp),
                    ) {
                      Icon(Icons.Rounded.Delete, contentDescription = s.deleteIrTitle, modifier = Modifier.size(15.dp))
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // GPIO Pins Card
    item {
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(s.irPinsTitle, style = MaterialTheme.typography.titleMedium)

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExposedDropdownMenuBox(
              expanded = txExpanded,
              onExpandedChange = { txExpanded = it },
              modifier = Modifier.weight(1f),
            ) {
              OutlinedTextField(
                value = "GPIO $txPin",
                onValueChange = {},
                readOnly = true,
                label = { Text(s.irTxLabel) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(txExpanded) },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
              )
              ExposedDropdownMenu(expanded = txExpanded, onDismissRequest = { txExpanded = false }) {
                ALLOWED_IR_PINS.forEach { p ->
                  DropdownMenuItem(
                    text = { Text("GPIO $p") },
                    onClick = {
                      txPin = p
                      txExpanded = false
                    },
                  )
                }
              }
            }

            ExposedDropdownMenuBox(
              expanded = rxExpanded,
              onExpandedChange = { rxExpanded = it },
              modifier = Modifier.weight(1f),
            ) {
              OutlinedTextField(
                value = "GPIO $rxPin",
                onValueChange = {},
                readOnly = true,
                label = { Text(s.irRxLabel) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(rxExpanded) },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
              )
              ExposedDropdownMenu(expanded = rxExpanded, onDismissRequest = { rxExpanded = false }) {
                ALLOWED_IR_PINS.forEach { p ->
                  DropdownMenuItem(
                    text = { Text("GPIO $p") },
                    onClick = {
                      rxPin = p
                      rxExpanded = false
                    },
                  )
                }
              }
            }
          }

          Button(
            onClick = { onSavePins(txPin, rxPin) },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().height(42.dp),
          ) {
            Text(s.savePinsBtn)
          }
        }
      }
    }
  }

  renamingSignal?.let { sig ->
    var updatedName by remember(sig) { mutableStateOf(sig.name) }
    AlertDialog(
      onDismissRequest = { renamingSignal = null },
      title = { Text(s.renameIrTitle) },
      text = {
        OutlinedTextField(
          value = updatedName,
          onValueChange = { updatedName = it },
          label = { Text(s.signalNameLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onRenameSignal(sig, updatedName)
            renamingSignal = null
          },
        ) { Text(s.save) }
      },
      dismissButton = {
        TextButton(onClick = { renamingSignal = null }) { Text(s.cancel) }
      },
    )
  }

  deletingSignal?.let { sig ->
    val used =
      uiState.commands.any { cmd ->
        cmd.steps.any { it.type.equals("ir", true) && it.`val` == sig.id.toString() }
      }
    AlertDialog(
      onDismissRequest = { deletingSignal = null },
      title = { Text(s.deleteIrTitle) },
      text = {
        Text(
          "\"${sig.name}\"" +
            if (used) "\n${s.deleteIrUsedWarning}" else "",
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onDeleteSignal(sig)
            deletingSignal = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = ext.bad, contentColor = Color.White),
        ) { Text(s.deleteWord) }
      },
      dismissButton = {
        TextButton(onClick = { deletingSignal = null }) { Text(s.cancel) }
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MicSubScreen(
  uiState: VoiceHubUiState,
  onSaveMicConfig: (Int, Int) -> Unit,
  onSaveClapConfig: (Boolean, Int, Int, Int, Int) -> Unit,
) {
  val s = LocalAppStrings.current
  val mic = uiState.micStatus
  var gain by remember(mic?.g) { mutableIntStateOf(mic?.g ?: 16) }
  var vadThreshold by remember(mic?.v) { mutableIntStateOf(mic?.v ?: 12) }

  val clap = uiState.clapStatus
  var clapOn by remember(clap?.on) { mutableStateOf(clap?.isEnabled ?: true) }
  var clapMinPeak by remember(clap?.p) {
    mutableIntStateOf((clap?.p ?: 1500f).roundToInt().coerceIn(200, 20000))
  }
  var clapMaxPeak by remember(clap?.x) {
    mutableIntStateOf((clap?.x ?: 32768f).roundToInt().coerceIn(400, 32768))
  }
  var clapDoubleAction by remember(clap?.m2) { mutableIntStateOf((clap?.m2 ?: 1).coerceIn(0, 2)) }
  var clapTripleAction by remember(clap?.m3) { mutableIntStateOf((clap?.m3 ?: 2).coerceIn(0, 2)) }
  var m2Expanded by remember { mutableStateOf(false) }
  var m3Expanded by remember { mutableStateOf(false) }

  val clapActionOptions =
    listOf(
      0 to s.v63.clapActionNone,
      1 to s.v63.clapActionRelay1,
      2 to s.v63.clapActionRelay2,
    )

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(s.micTitle, style = MaterialTheme.typography.titleMedium)

        Column {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(s.micGainLabel, style = MaterialTheme.typography.titleSmall)
            Text(
              "${gain}x",
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Text(
            s.micGainHint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Slider(
            value = gain.toFloat(),
            onValueChange = { gain = (it.roundToInt() / 2) * 2 },
            valueRange = 2f..128f,
            steps = 62,
          )
        }

        Column {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(s.micVadLabel, style = MaterialTheme.typography.titleSmall)
            Text(
              "$vadThreshold",
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Text(
            s.micVadHint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Slider(
            value = vadThreshold.toFloat(),
            onValueChange = { vadThreshold = it.roundToInt() },
            valueRange = 2f..60f,
            steps = 57,
          )
        }

        Button(
          onClick = { onSaveMicConfig(gain, vadThreshold) },
          enabled = !uiState.isRemoteMode,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("mic_save_button"),
        ) {
          Text(s.saveMicBtn)
        }

        if (mic != null) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text =
                String.format(
                  Locale.US,
                  "Noise: %.1f | Peak: %.0f · Gain: %.1fx · Speech: %d ms",
                  mic.n,
                  mic.pk,
                  mic.gain,
                  mic.ms,
                ),
              fontFamily = JetBrainsMonoFontFamily,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(10.dp),
            )
          }
        }
      }
    }

    // Clap Control Settings Card (/api/clap)
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(s.v63.clapSettingsTitle, style = MaterialTheme.typography.titleMedium)
            Text(
              s.v63.clapEnableLabel,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = clapOn,
            onCheckedChange = { clapOn = it },
            enabled = !uiState.isRemoteMode,
            modifier = Modifier.testTag("clap_enable_switch"),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ExposedDropdownMenuBox(
            expanded = m2Expanded,
            onExpandedChange = { if (!uiState.isRemoteMode) m2Expanded = it },
            modifier = Modifier.weight(1f),
          ) {
            OutlinedTextField(
              value = clapActionOptions.firstOrNull { it.first == clapDoubleAction }?.second ?: s.v63.clapActionRelay1,
              onValueChange = {},
              readOnly = true,
              enabled = !uiState.isRemoteMode,
              label = { Text(s.v63.clapDoubleLabel, maxLines = 1) },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(m2Expanded) },
              modifier =
                Modifier
                  .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                  .fillMaxWidth()
                  .testTag("clap_m2_dropdown"),
            )
            ExposedDropdownMenu(expanded = m2Expanded, onDismissRequest = { m2Expanded = false }) {
              clapActionOptions.forEach { (id, label) ->
                DropdownMenuItem(
                  text = { Text(label) },
                  onClick = {
                    clapDoubleAction = id
                    m2Expanded = false
                  },
                )
              }
            }
          }

          ExposedDropdownMenuBox(
            expanded = m3Expanded,
            onExpandedChange = { if (!uiState.isRemoteMode) m3Expanded = it },
            modifier = Modifier.weight(1f),
          ) {
            OutlinedTextField(
              value = clapActionOptions.firstOrNull { it.first == clapTripleAction }?.second ?: s.v63.clapActionRelay2,
              onValueChange = {},
              readOnly = true,
              enabled = !uiState.isRemoteMode,
              label = { Text(s.v63.clapTripleLabel, maxLines = 1) },
              trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(m3Expanded) },
              modifier =
                Modifier
                  .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                  .fillMaxWidth()
                  .testTag("clap_m3_dropdown"),
            )
            ExposedDropdownMenu(expanded = m3Expanded, onDismissRequest = { m3Expanded = false }) {
              clapActionOptions.forEach { (id, label) ->
                DropdownMenuItem(
                  text = { Text(label) },
                  onClick = {
                    clapTripleAction = id
                    m3Expanded = false
                  },
                )
              }
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(s.v63.clapMinPeakLabel, style = MaterialTheme.typography.titleSmall)
            Text(
              text = "$clapMinPeak",
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Text(
            s.v63.clapMinPeakHint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            OutlinedButton(
              onClick = { clapMinPeak = (clapMinPeak - 100).coerceIn(200, 20000) },
              enabled = !uiState.isRemoteMode && clapMinPeak > 200,
              contentPadding = PaddingValues(horizontal = 8.dp),
              modifier = Modifier.height(48.dp).testTag("clap_peak_minus_button"),
            ) {
              Icon(Icons.Rounded.Remove, contentDescription = "-100", modifier = Modifier.size(16.dp))
            }
            Slider(
              value = clapMinPeak.toFloat(),
              onValueChange = {
                clapMinPeak = ((it / 100f).roundToInt() * 100).coerceIn(200, 20000)
              },
              valueRange = 200f..20000f,
              enabled = !uiState.isRemoteMode,
              modifier = Modifier.weight(1f).testTag("clap_peak_slider"),
            )
            OutlinedButton(
              onClick = { clapMinPeak = (clapMinPeak + 100).coerceIn(200, 20000) },
              enabled = !uiState.isRemoteMode && clapMinPeak < 20000,
              contentPadding = PaddingValues(horizontal = 8.dp),
              modifier = Modifier.height(48.dp).testTag("clap_peak_plus_button"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = "+100", modifier = Modifier.size(16.dp))
            }
          }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(s.v63.clapMaxPeakLabel, style = MaterialTheme.typography.titleSmall)
            Text(
              text = "$clapMaxPeak",
              fontFamily = JetBrainsMonoFontFamily,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Text(
            s.v63.clapMaxPeakHint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            OutlinedButton(
              onClick = { clapMaxPeak = (clapMaxPeak - 100).coerceIn(400, 32768) },
              enabled = !uiState.isRemoteMode && clapMaxPeak > 400,
              contentPadding = PaddingValues(horizontal = 8.dp),
              modifier = Modifier.height(48.dp).testTag("clap_max_peak_minus_button"),
            ) {
              Icon(Icons.Rounded.Remove, contentDescription = "-100", modifier = Modifier.size(16.dp))
            }
            Slider(
              value = clapMaxPeak.toFloat(),
              onValueChange = {
                clapMaxPeak = ((it / 100f).roundToInt() * 100).coerceIn(400, 32768)
              },
              valueRange = 400f..32768f,
              enabled = !uiState.isRemoteMode,
              modifier = Modifier.weight(1f).testTag("clap_max_peak_slider"),
            )
            OutlinedButton(
              onClick = { clapMaxPeak = (clapMaxPeak + 100).coerceIn(400, 32768) },
              enabled = !uiState.isRemoteMode && clapMaxPeak < 32768,
              contentPadding = PaddingValues(horizontal = 8.dp),
              modifier = Modifier.height(48.dp).testTag("clap_max_peak_plus_button"),
            ) {
              Icon(Icons.Rounded.Add, contentDescription = "+100", modifier = Modifier.size(16.dp))
            }
          }
        }

        Button(
          onClick = { onSaveClapConfig(clapOn, clapMinPeak, clapMaxPeak, clapDoubleAction, clapTripleAction) },
          enabled = !uiState.isRemoteMode,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("clap_save_button"),
        ) {
          Text(s.v63.clapSaveBtn)
        }

        if (clap != null) {
          val diagText =
            if (clap.at < 0L) {
              s.v63.clapNoDetectionYet
            } else {
              String.format(
                Locale.US,
                "%s %d · %d%s",
                s.v63.clapLastClapPrefix,
                clap.pk.roundToInt(),
                clap.at,
                s.v63.clapSecAgoUnit,
              )
            }
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = diagText,
              fontFamily = JetBrainsMonoFontFamily,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(10.dp).testTag("clap_diag_banner"),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun BackupSubScreen(
  uiState: VoiceHubUiState,
  onExportBackup: suspend () -> Result<String>,
  onParseBackup: suspend (String) -> Result<BackupPayload>,
  onImportBackup: (BackupPayload, Boolean) -> Unit,
  onRestoreDeviceBackup: () -> Unit,
  onExportAppBackup: suspend () -> Result<String>,
  onParseAppBackup: (String) -> Result<FullAppBackupPayload>,
  onImportAppBackup: (FullAppBackupPayload) -> Unit,
  onShowToast: (String, Boolean) -> Unit,
) {
  val s = LocalAppStrings.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var pendingJson by remember { mutableStateOf<String?>(null) }
  var pendingImportPayload by remember { mutableStateOf<BackupPayload?>(null) }
  var pendingAppJson by remember { mutableStateOf<String?>(null) }
  var pendingAppImportPayload by remember { mutableStateOf<FullAppBackupPayload?>(null) }
  var showRestoreDeviceConfirm by remember { mutableStateOf(false) }

  val exportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
      val json = pendingJson
      pendingJson = null
      if (uri != null && json != null) {
        scope.launch {
          runCatching {
            withContext(Dispatchers.IO) {
              context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
              }
            }
          }.onSuccess { onShowToast("Backup JSON exported successfully", false) }
            .onFailure { onShowToast("Failed to write backup file", true) }
        }
      }
    }

  val importLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
      if (uri != null) {
        scope.launch {
          val text =
            runCatching {
              withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
              }
            }.getOrNull()
          if (text.isNullOrBlank()) {
            onShowToast("Could not read selected file", true)
            return@launch
          }
          onParseBackup(text).onSuccess { payload ->
            if (payload.commands.isEmpty() && payload.ir.isEmpty()) {
              onShowToast("No valid commands or IR signals found in file", true)
            } else {
              pendingImportPayload = payload
            }
          }
        }
      }
    }

  val exportAppLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
      val json = pendingAppJson
      pendingAppJson = null
      if (uri != null && json != null) {
        scope.launch {
          runCatching {
            withContext(Dispatchers.IO) {
              context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
              }
            }
          }.onSuccess { onShowToast(s.v63.appBackupExportedToast, false) }
            .onFailure { onShowToast("Failed to write settings backup file", true) }
        }
      }
    }

  val importAppLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
      if (uri != null) {
        scope.launch {
          val text =
            runCatching {
              withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
              }
            }.getOrNull()
          if (text.isNullOrBlank()) {
            onShowToast(s.v63.appBackupInvalidToast, true)
            return@launch
          }
          onParseAppBackup(text)
            .onSuccess { payload -> pendingAppImportPayload = payload }
            .onFailure { onShowToast(s.v63.appBackupInvalidToast, true) }
        }
      }
    }

  Column(
    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(s.backupTitle, style = MaterialTheme.typography.titleMedium)
        Text(
          s.backupDesc,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              scope.launch {
                onExportBackup().onSuccess { json ->
                  pendingJson = json
                  val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                  exportLauncher.launch("voice-hub-backup-$dateStr.json")
                }
              }
            },
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.weight(1f).height(44.dp).testTag("backup_export_button"),
          ) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(s.exportJsonBtn, style = MaterialTheme.typography.labelMedium)
          }
          Button(
            onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.weight(1f).height(44.dp).testTag("backup_import_button"),
          ) {
            Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(s.importJsonBtn, style = MaterialTheme.typography.labelMedium)
          }
        }
      }
    }

    // Device Auto-Backup Restore Card (POST /api/restore -> commands.json.bak)
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(s.v63.deviceBackupTitle, style = MaterialTheme.typography.titleMedium)
        Text(
          s.v63.deviceBackupDesc,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
          onClick = { showRestoreDeviceConfirm = true },
          enabled = !uiState.isRemoteMode && !uiState.isRestoringBackup,
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("backup_restore_device_button"),
        ) {
          Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(s.v63.restoreDeviceBackupBtn, fontWeight = FontWeight.SemiBold)
        }
      }
    }

    // Full App Settings & Power Strip Config Backup Card
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(s.v63.appBackupTitle, style = MaterialTheme.typography.titleMedium)
        Text(
          s.v63.appBackupDesc,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              scope.launch {
                onExportAppBackup().onSuccess { json ->
                  pendingAppJson = json
                  val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                  exportAppLauncher.launch("voice-hub-settings-$dateStr.json")
                }
              }
            },
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("app_backup_export_button"),
          ) {
            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(s.v63.exportAppSettingsBtn, style = MaterialTheme.typography.labelMedium)
          }
          Button(
            onClick = { importAppLauncher.launch(arrayOf("application/json", "*/*")) },
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            modifier = Modifier.weight(1f).height(48.dp).testTag("app_backup_import_button"),
          ) {
            Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(s.v63.importAppSettingsBtn, style = MaterialTheme.typography.labelMedium)
          }
        }
      }
    }
  }

  if (showRestoreDeviceConfirm) {
    AlertDialog(
      onDismissRequest = { showRestoreDeviceConfirm = false },
      title = { Text(s.v63.restoreConfirmTitle) },
      text = { Text(s.v63.restoreConfirmBody) },
      confirmButton = {
        Button(
          onClick = {
            showRestoreDeviceConfirm = false
            onRestoreDeviceBackup()
          },
          modifier = Modifier.testTag("confirm_restore_device_backup"),
        ) {
          Text(s.v63.restoreConfirmYes)
        }
      },
      dismissButton = {
        TextButton(onClick = { showRestoreDeviceConfirm = false }) { Text(s.cancel) }
      },
    )
  }

  pendingImportPayload?.let { payload ->
    AlertDialog(
      onDismissRequest = { pendingImportPayload = null },
      title = { Text(s.importTitle) },
      text = {
        Text("${payload.commands.size} ${s.commandsSectionTitle} / ${payload.ir.size} IR")
      },
      confirmButton = {
        Button(
          onClick = {
            onImportBackup(payload, true)
            pendingImportPayload = null
          },
        ) {
          Text(s.replaceAllBtn)
        }
      },
      dismissButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(onClick = { pendingImportPayload = null }) { Text(s.cancel) }
          OutlinedButton(
            onClick = {
              onImportBackup(payload, false)
              pendingImportPayload = null
            },
          ) {
            Text(s.appendBtn)
          }
        }
      },
    )
  }

  pendingAppImportPayload?.let { payload ->
    AlertDialog(
      onDismissRequest = { pendingAppImportPayload = null },
      title = { Text(s.v63.importAppSettingsTitle) },
      text = {
        val cfg = payload.stripConfig
        val st = payload.settings
        Text(
          "${st.outletNames.size} outlets · ${cfg.rooms.size} rooms · ${cfg.schedules.size} schedules · ${cfg.powerAutomations.size} automations",
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onImportAppBackup(payload)
            pendingAppImportPayload = null
          },
          modifier = Modifier.testTag("confirm_import_app_settings"),
        ) {
          Text(s.v63.applyAppSettingsBtn)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingAppImportPayload = null }) { Text(s.cancel) }
      },
    )
  }
}

private fun formatUptime(seconds: Long): String {
  val d = seconds / 86400
  val h = (seconds % 86400) / 3600
  val m = (seconds % 3600) / 60
  return buildString {
    if (d > 0) append("${d}d ")
    append("${h}h ${m}m")
  }
}
