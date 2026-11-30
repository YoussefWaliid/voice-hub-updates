package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.local.UserPreferences
import com.example.data.model.ConnectionMode
import com.example.data.model.RelayMappingMode
import com.example.data.remote.AppUpdateInfo
import com.example.data.remote.DiscoveredEspDevice
import com.example.ui.theme.AppLanguage
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalVoiceHubColors
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.ApkDownloadState
import com.example.ui.viewmodel.UpdateCheckStatus
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsBottomSheet(
  prefs: UserPreferences,
  isTesting: Boolean,
  testResult: String?,
  isTestingMqtt: Boolean,
  mqttTestResult: String?,
  onDismiss: () -> Unit,
  onConnectionModeChange: (ConnectionMode) -> Unit,
  onSaveHost: (String) -> Unit,
  onTestConnection: (String) -> Unit,
  onSaveMqttConfig: (String, Int, String, String, String) -> Unit,
  onTestMqttConnection: (String, Int, String, String, String) -> Unit,
  onThemeChange: (ThemeMode) -> Unit,
  onLanguageChange: (AppLanguage) -> Unit,
  onPollIntervalChange: (Long) -> Unit,
  onRelayMappingChange: (RelayMappingMode) -> Unit,
  onHapticsChange: (Boolean) -> Unit,
  isScanningLan: Boolean,
  discoveredDevices: List<DiscoveredEspDevice>,
  lanScanCompletedEmpty: Boolean,
  onScanLan: () -> Unit,
  onSelectDiscoveredEsp: (String) -> Unit,
  onAutoSwitchModeChange: (Boolean) -> Unit,
  onAlertOnHubDisconnectChange: (Boolean) -> Unit,
  onBiometricLockChange: (Boolean) -> Unit = {},
  onVoiceLanguageChange: (String) -> Unit = {},
  isCheckingUpdate: Boolean,
  updateCheckStatus: UpdateCheckStatus?,
  apkDownloadState: ApkDownloadState,
  onSaveUpdateConfig: (String, Boolean) -> Unit,
  onAutoCheckUpdatesChange: (Boolean) -> Unit,
  onCheckForUpdates: (String) -> Unit,
  onDownloadUpdate: (AppUpdateInfo) -> Unit,
  onOpenDownloads: () -> Unit,
  onOpenUpdateUrl: (String) -> Unit,
  onCopyUpdateUrl: (String) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var hostInput by remember(prefs.espHost) {
    mutableStateOf(prefs.espHost.removePrefix("http://"))
  }
  var mqttHostInput by remember(prefs.mqttHost) { mutableStateOf(prefs.mqttHost) }
  var mqttPortInput by remember(prefs.mqttPort) { mutableStateOf(prefs.mqttPort.toString()) }
  var mqttUserInput by remember(prefs.mqttUser) { mutableStateOf(prefs.mqttUser) }
  var mqttPassInput by remember(prefs.mqttPass) { mutableStateOf(prefs.mqttPass) }
  var mqttPrefixInput by remember(prefs.mqttPrefix) { mutableStateOf(prefs.mqttPrefix) }
  var showMqttPass by remember { mutableStateOf(false) }
  var updateUrlInput by remember(prefs.updateCheckUrl) { mutableStateOf(prefs.updateCheckUrl) }

  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surface,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp)
          .navigationBarsPadding()
          .padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          Icons.Rounded.Router,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(s.settingsTitle, style = MaterialTheme.typography.headlineSmall)
      }

      // Connection Mode Switcher (Default: LOCAL)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(s.connectionModeTitle, style = MaterialTheme.typography.titleSmall)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = prefs.connectionMode == ConnectionMode.LOCAL,
            onClick = { onConnectionModeChange(ConnectionMode.LOCAL) },
            label = { Text(s.modeLocalFull) },
            leadingIcon = {
              Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            modifier = Modifier.weight(1f).testTag("settings_mode_local"),
          )
          FilterChip(
            selected = prefs.connectionMode == ConnectionMode.REMOTE,
            onClick = { onConnectionModeChange(ConnectionMode.REMOTE) },
            label = { Text(s.modeRemoteFull) },
            leadingIcon = {
              Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp))
            },
            modifier = Modifier.weight(1f).testTag("settings_mode_remote"),
          )
        }
      }

      // Show active connection card first, secondary card right below
      val localCard: @Composable () -> Unit = {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.background,
          border =
            BorderStroke(
              width = if (prefs.connectionMode == ConnectionMode.LOCAL) 1.5.dp else 1.dp,
              color =
                if (prefs.connectionMode == ConnectionMode.LOCAL) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.outline,
            ),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                Icons.Rounded.Wifi,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
              Text(s.espAddressTitle, style = MaterialTheme.typography.titleSmall)
            }
            Text(
              s.espAddressDesc,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
              value = hostInput,
              onValueChange = { hostInput = it },
              label = { Text(s.ipOrHostnameLabel) },
              placeholder = { Text("192.168.1.50") },
              prefix = { Text("http://", fontFamily = JetBrainsMonoFontFamily) },
              singleLine = true,
              keyboardOptions =
                KeyboardOptions(
                  keyboardType = KeyboardType.Uri,
                  imeAction = ImeAction.Done,
                ),
              keyboardActions = KeyboardActions(onDone = { onTestConnection(hostInput) }),
              modifier = Modifier.fillMaxWidth().testTag("settings_host_input"),
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { onTestConnection(hostInput) },
                enabled = !isTesting && hostInput.isNotBlank(),
                modifier = Modifier.weight(1f).testTag("settings_test_button"),
              ) {
                if (isTesting) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                  )
                } else {
                  Text(s.testAndConnect)
                }
              }
              Button(
                onClick = {
                  onSaveHost(hostInput)
                  onDismiss()
                },
                enabled = hostInput.isNotBlank(),
                modifier = Modifier.weight(1f).testTag("settings_save_button"),
              ) {
                Text(s.save)
              }
            }

            OutlinedButton(
              onClick = onScanLan,
              enabled = !isScanningLan,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_scan_esp_button"),
            ) {
              if (isScanningLan) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
                Text(s.smart.scanningWifiText)
              } else {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.smart.scanWifiBtn)
              }
            }

            if (discoveredDevices.isNotEmpty()) {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = s.smart.discoveredDevicesTitle,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
                FlowRow(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  discoveredDevices.forEach { dev ->
                    val label = buildString {
                      append(dev.ip)
                      if (dev.wakeWord.isNotBlank()) append(" · ${dev.wakeWord}")
                      if (dev.rssi != 0) append(" · ${dev.rssi} dBm")
                    }
                    FilterChip(
                      selected = hostInput.trim() == dev.ip,
                      onClick = {
                        hostInput = dev.ip
                        onSelectDiscoveredEsp(dev.ip)
                      },
                      label = {
                        Text(
                          text = label,
                          fontFamily = JetBrainsMonoFontFamily,
                          style = MaterialTheme.typography.labelSmall,
                        )
                      },
                      modifier = Modifier.testTag("settings_discovered_esp_${dev.ip}"),
                    )
                  }
                }
              }
            } else if (lanScanCompletedEmpty && !isScanningLan) {
              Text(
                text = s.smart.noHubFoundLan,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            if (!testResult.isNullOrBlank()) {
              val isSuccess = testResult.startsWith("Connected")
              TestResultBanner(text = testResult, isSuccess = isSuccess, ext = ext)
            }
          }
        }
      }

      val remoteCard: @Composable () -> Unit = {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.background,
          border =
            BorderStroke(
              width = if (prefs.connectionMode == ConnectionMode.REMOTE) 1.5.dp else 1.dp,
              color =
                if (prefs.connectionMode == ConnectionMode.REMOTE) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.outline,
            ),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                Icons.Rounded.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
              )
              Text(s.mqttSettingsTitle, style = MaterialTheme.typography.titleSmall)
            }
            Text(
              s.mqttSettingsDesc,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = mqttHostInput,
                onValueChange = { mqttHostInput = it },
                label = { Text(s.mqttHostLabel) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                modifier = Modifier.weight(2.3f).testTag("settings_mqtt_host_input"),
              )
              OutlinedTextField(
                value = mqttPortInput,
                onValueChange = { v -> mqttPortInput = v.filter { it.isDigit() } },
                label = { Text(s.mqttPortLabel) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f).testTag("settings_mqtt_port_input"),
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedTextField(
                value = mqttUserInput,
                onValueChange = { mqttUserInput = it },
                label = { Text(s.mqttUserLabel) },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("settings_mqtt_user_input"),
              )
              OutlinedTextField(
                value = mqttPassInput,
                onValueChange = { mqttPassInput = it },
                label = { Text(s.mqttPassLabel) },
                singleLine = true,
                visualTransformation =
                  if (showMqttPass) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                  IconButton(onClick = { showMqttPass = !showMqttPass }) {
                    Icon(
                      imageVector = if (showMqttPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                      contentDescription = null,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                },
                modifier = Modifier.weight(1f).testTag("settings_mqtt_pass_input"),
              )
            }

            OutlinedTextField(
              value = mqttPrefixInput,
              onValueChange = { mqttPrefixInput = it },
              label = { Text(s.mqttPrefixLabel) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("settings_mqtt_prefix_input"),
            )

            val parsedPort = mqttPortInput.toIntOrNull() ?: 8883
            val mqttInputsValid = mqttHostInput.isNotBlank() && mqttPrefixInput.isNotBlank()

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = {
                  onTestMqttConnection(mqttHostInput, parsedPort, mqttUserInput, mqttPassInput, mqttPrefixInput)
                },
                enabled = !isTestingMqtt && mqttInputsValid,
                modifier = Modifier.weight(1f).testTag("settings_mqtt_test_button"),
              ) {
                if (isTestingMqtt) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                  )
                } else {
                  Text(s.mqttTestBtn)
                }
              }
              Button(
                onClick = {
                  onSaveMqttConfig(mqttHostInput, parsedPort, mqttUserInput, mqttPassInput, mqttPrefixInput)
                  onDismiss()
                },
                enabled = mqttInputsValid,
                modifier = Modifier.weight(1f).testTag("settings_mqtt_save_button"),
              ) {
                Text(s.mqttSaveBtn)
              }
            }

            if (!mqttTestResult.isNullOrBlank()) {
              val isSuccess = mqttTestResult.startsWith("Connected")
              TestResultBanner(text = mqttTestResult, isSuccess = isSuccess, ext = ext)
            }
          }
        }
      }

      if (prefs.connectionMode == ConnectionMode.REMOTE) {
        remoteCard()
        localCard()
      } else {
        localCard()
        remoteCard()
      }

      // Auto Local / Remote Switching (Zero-Permission NetworkCallback + ESP Probe)
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              Icons.Rounded.SwapHoriz,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(s.smart.autoSwitchTitle, style = MaterialTheme.typography.titleSmall)
              Text(
                s.smart.autoSwitchDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Switch(
            checked = prefs.autoSwitchMode,
            onCheckedChange = onAutoSwitchModeChange,
            modifier = Modifier.testTag("settings_auto_switch_mode"),
          )
        }
      }

      HorizontalDivider(color = MaterialTheme.colorScheme.outline)

      // Language Switcher
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            Icons.Rounded.Language,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(s.languageTitle, style = MaterialTheme.typography.titleSmall)
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AppLanguage.entries.forEach { lang ->
            FilterChip(
              selected = prefs.language == lang,
              onClick = { onLanguageChange(lang) },
              label = { Text(lang.label) },
              modifier = Modifier.weight(1f).testTag("lang_chip_${lang.name.lowercase()}"),
            )
          }
        }
      }

      // Theme Mode
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(s.appearanceTitle, style = MaterialTheme.typography.titleSmall)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ThemeMode.entries.forEach { mode ->
            val selected = prefs.themeMode == mode
            val (label, icon) =
              when (mode) {
                ThemeMode.SYSTEM -> s.themeSystem to Icons.Rounded.SettingsSuggest
                ThemeMode.LIGHT -> s.themeLight to Icons.Rounded.LightMode
                ThemeMode.DARK -> s.themeDark to Icons.Rounded.DarkMode
              }
            FilterChip(
              selected = selected,
              onClick = { onThemeChange(mode) },
              label = { Text(label) },
              leadingIcon = {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
              },
              modifier = Modifier.weight(1f).testTag("theme_chip_${mode.name.lowercase()}"),
            )
          }
        }
      }

      // Polling Rate
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(s.refreshRateTitle, style = MaterialTheme.typography.titleSmall)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          listOf(1000L to s.rateFast, 2000L to s.rateDefault, 5000L to s.rateEco).forEach {
            (ms, label) ->
            FilterChip(
              selected = prefs.pollIntervalMs == ms,
              onClick = { onPollIntervalChange(ms) },
              label = { Text(label) },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // Relay 1 & 2 Assignment (Ceiling Light / Ring Light)
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(s.relayMappingTitle, style = MaterialTheme.typography.titleSmall)
        Text(
          s.relayMappingDesc,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          listOf(
            Triple(RelayMappingMode.AUTO, s.relayMapAuto, "settings_relay_map_auto"),
            Triple(RelayMappingMode.CEIL_1_RING_2, s.relayMapCeil1, "settings_relay_map_ceil1"),
            Triple(RelayMappingMode.RING_1_CEIL_2, s.relayMapRing1, "settings_relay_map_ring1"),
          ).forEach { (mode, label, tag) ->
            FilterChip(
              selected = prefs.relayMappingMode == mode,
              onClick = { onRelayMappingChange(mode) },
              label = { Text(label, maxLines = 1) },
              modifier = Modifier.testTag(tag),
            )
          }
        }
      }

      // Haptics
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              Icons.Rounded.Vibration,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column {
              Text(s.hapticsTitle, style = MaterialTheme.typography.titleSmall)
              Text(
                s.hapticsSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Switch(
            checked = prefs.hapticsEnabled,
            onCheckedChange = onHapticsChange,
            modifier = Modifier.testTag("settings_haptics_switch"),
          )
        }
      }

      // Immediate OS Alert on Hub Disconnect
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              Icons.Rounded.Notifications,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(s.smart.disconnectAlertTitle, style = MaterialTheme.typography.titleSmall)
              Text(
                s.smart.disconnectAlertDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Switch(
            checked = prefs.alertOnHubDisconnect,
            onCheckedChange = onAlertOnHubDisconnectChange,
            modifier = Modifier.testTag("settings_disconnect_alert_switch"),
          )
        }
      }

      // Mic Speech Recognition Language (Arabic ar-EG by default / English en-US)
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              Icons.Rounded.Language,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(s.smart.voiceLangTitle, style = MaterialTheme.typography.titleSmall)
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            val isAr = prefs.voiceLanguage.startsWith("ar", ignoreCase = true)
            FilterChip(
              selected = isAr,
              onClick = { onVoiceLanguageChange("ar-EG") },
              label = { Text(s.smart.voiceLangArabic) },
              modifier = Modifier.weight(1f).testTag("settings_voice_lang_ar"),
            )
            FilterChip(
              selected = !isAr,
              onClick = { onVoiceLanguageChange("en-US") },
              label = { Text(s.smart.voiceLangEnglish) },
              modifier = Modifier.weight(1f).testTag("settings_voice_lang_en"),
            )
          }
        }
      }

      // Biometric Lock for Critical Actions (All OFF, PC OFF, ESP32 Reboot)
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
          ) {
            Icon(
              Icons.Rounded.Fingerprint,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(s.smart.biometricLockTitle, style = MaterialTheme.typography.titleSmall)
              Text(
                s.smart.biometricLockDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Switch(
            checked = prefs.biometricLockEnabled,
            onCheckedChange = onBiometricLockChange,
            modifier = Modifier.testTag("settings_biometric_lock_switch"),
          )
        }
      }

      // App Updates (GitHub Releases / Custom version.json)
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              modifier = Modifier.weight(1f),
            ) {
              Icon(
                Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(s.update.sectionTitle, style = MaterialTheme.typography.titleSmall)
            }
            Surface(
              shape = CircleShape,
              color = ext.chip,
            ) {
              Text(
                text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }

          Text(
            s.update.sectionDesc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          OutlinedTextField(
            value = updateUrlInput,
            onValueChange = { updateUrlInput = it },
            label = { Text(s.update.sourceUrlLabel) },
            placeholder = { Text(s.update.sourceUrlPlaceholder) },
            singleLine = true,
            keyboardOptions =
              KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
              ),
            keyboardActions = KeyboardActions(onDone = { onCheckForUpdates(updateUrlInput) }),
            modifier = Modifier.fillMaxWidth().testTag("settings_update_url_input"),
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(s.update.autoCheckTitle, style = MaterialTheme.typography.labelLarge)
              Text(
                s.update.autoCheckSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = prefs.autoCheckUpdates,
              onCheckedChange = onAutoCheckUpdatesChange,
              modifier = Modifier.testTag("settings_auto_update_switch"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { onCheckForUpdates(updateUrlInput) },
              enabled = !isCheckingUpdate && updateUrlInput.isNotBlank(),
              modifier = Modifier.weight(1f).height(48.dp).testTag("settings_check_updates_button"),
            ) {
              if (isCheckingUpdate) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(6.dp))
                Text(s.update.checkingText, maxLines = 1, overflow = TextOverflow.Ellipsis)
              } else {
                Text(s.update.checkNowBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
            Button(
              onClick = { onSaveUpdateConfig(updateUrlInput, prefs.autoCheckUpdates) },
              modifier = Modifier.height(48.dp).testTag("settings_save_update_url_button"),
            ) {
              Text(s.save)
            }
          }

          when (updateCheckStatus) {
            is UpdateCheckStatus.UpToDate -> {
              TestResultBanner(
                text = "${s.update.upToDateText} (v${updateCheckStatus.versionName})",
                isSuccess = true,
                ext = ext,
              )
            }
            is UpdateCheckStatus.Error -> {
              TestResultBanner(
                text = updateCheckStatus.message,
                isSuccess = false,
                ext = ext,
              )
            }
            is UpdateCheckStatus.Available -> {
              val info = updateCheckStatus.info
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(
                  modifier = Modifier.padding(10.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text = "${s.update.updateAvailableBanner}: v${info.versionName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                  if (info.releaseNotes.isNotBlank()) {
                    Surface(
                      shape = RoundedCornerShape(8.dp),
                      color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                      ) {
                        Text(
                          text = s.update.whatsNewTitle,
                          style = MaterialTheme.typography.labelSmall,
                          fontWeight = FontWeight.Bold,
                          color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                          text = info.releaseNotes,
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurface,
                          maxLines = 6,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                  }
                  when (apkDownloadState) {
                    is ApkDownloadState.Downloading -> {
                      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val sizeText =
                          if (apkDownloadState.totalBytes > 0L) {
                            String.format(
                              Locale.US,
                              "%d%% · %.1f / %.1f MB",
                              apkDownloadState.progressPercent,
                              apkDownloadState.downloadedBytes / 1_048_576f,
                              apkDownloadState.totalBytes / 1_048_576f,
                            )
                          } else {
                            s.update.downloadingText
                          }
                        Text(
                          text = sizeText,
                          fontFamily = JetBrainsMonoFontFamily,
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        if (apkDownloadState.totalBytes > 0L) {
                          LinearProgressIndicator(
                            progress = { apkDownloadState.progressPercent / 100f },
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
                        color = ext.ok,
                      )
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        Button(
                          onClick = onOpenDownloads,
                          modifier = Modifier.weight(1f).height(48.dp).testTag("settings_open_downloads_button"),
                        ) {
                          Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                          Spacer(Modifier.width(6.dp))
                          Text(s.update.openDownloadsBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                          onClick = { onOpenUpdateUrl(info.downloadUrl) },
                          modifier = Modifier.height(48.dp).testTag("settings_browser_fallback_button"),
                        ) {
                          Icon(Icons.Rounded.OpenInBrowser, contentDescription = s.update.openInBrowserBtn, modifier = Modifier.size(16.dp))
                        }
                      }
                    }
                    is ApkDownloadState.Failed -> {
                      Text(
                        text = apkDownloadState.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.badText,
                      )
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        Button(
                          onClick = { onDownloadUpdate(info) },
                          modifier = Modifier.weight(1f).height(48.dp).testTag("settings_download_update_button"),
                        ) {
                          Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                          Spacer(Modifier.width(6.dp))
                          Text(s.update.downloadUpdateBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                          onClick = { onOpenUpdateUrl(info.downloadUrl) },
                          modifier = Modifier.height(48.dp),
                        ) {
                          Icon(Icons.Rounded.OpenInBrowser, contentDescription = s.update.openInBrowserBtn, modifier = Modifier.size(16.dp))
                        }
                      }
                    }
                    ApkDownloadState.Idle -> {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                      ) {
                        Button(
                          onClick = { onDownloadUpdate(info) },
                          modifier = Modifier.weight(1f).height(48.dp).testTag("settings_download_update_button"),
                        ) {
                          Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                          Spacer(Modifier.width(6.dp))
                          Text(s.update.downloadUpdateBtn, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                          onClick = { onOpenUpdateUrl(info.downloadUrl) },
                          modifier = Modifier.height(48.dp).testTag("settings_browser_update_button"),
                        ) {
                          Icon(
                            Icons.Rounded.OpenInBrowser,
                            contentDescription = s.update.openInBrowserBtn,
                            modifier = Modifier.size(16.dp),
                          )
                        }
                        OutlinedButton(
                          onClick = { onCopyUpdateUrl(info.downloadUrl) },
                          modifier = Modifier.height(48.dp).testTag("settings_copy_update_link_button"),
                        ) {
                          Icon(
                            Icons.Rounded.ContentCopy,
                            contentDescription = s.update.copyLinkBtn,
                            modifier = Modifier.size(16.dp),
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
            null -> Unit
          }
        }
      }

      Spacer(Modifier.height(2.dp))
      Text(
        s.stripPairingTip,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun TestResultBanner(
  text: String,
  isSuccess: Boolean,
  ext: com.example.ui.theme.VoiceHubExtendedColors,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = if (isSuccess) ext.okSoft else ext.badSoft,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (isSuccess) {
        Icon(
          Icons.Rounded.CheckCircle,
          contentDescription = null,
          tint = ext.ok,
          modifier = Modifier.size(16.dp),
        )
      }
      Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (isSuccess) ext.ok else ext.badText,
      )
    }
  }
}
