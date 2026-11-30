package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.SwapHoriz
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.IconButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.example.ui.util.BiometricAuthHelper
import com.example.ui.util.findFragmentActivity
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ConnectionState
import com.example.data.model.ControlDeviceKey
import com.example.data.model.ControlSlot
import com.example.data.model.DeviceLiveState
import com.example.data.model.DeviceStateSource
import com.example.data.model.VoiceCommand
import com.example.ui.components.ConnectionStatusChip
import com.example.ui.components.PinCommandDialog
import com.example.ui.components.RenameOutletDialog
import com.example.ui.components.performHaptic
import com.example.ui.theme.AppStrings
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalVoiceHubColors
import com.example.ui.viewmodel.VoiceHubUiState
import java.util.Locale

private fun ControlDeviceKey.localizedTitle(s: AppStrings): String =
  when (this) {
    ControlDeviceKey.CEIL -> s.ceilingLight
    ControlDeviceKey.RING -> s.ringLight
    ControlDeviceKey.TV -> s.tvName
    ControlDeviceKey.AC -> s.acName
  }

private enum class PendingConfirmAction {
  EVERYTHING_OFF,
  STRIP_ALL_OFF,
  PC_OFF,
  PC_SLEEP,
}

private data class ConfirmDialogConfig(
  val title: String,
  val body: String,
  val confirmLabel: String,
  val containerColor: Color,
  val contentColor: Color,
  val testTag: String,
)

@Composable
fun ControlScreen(
  uiState: VoiceHubUiState,
  onOpenSettings: () -> Unit,
  onPressDevice: (ControlDeviceKey) -> Unit,
  onToggleRelays: () -> Unit,
  onFlipDeviceState: (ControlDeviceKey) -> Unit,
  onToggleClap: () -> Unit,
  onToggleOutlet: (Int) -> Unit,
  onRenameOutlet: (Int, String) -> Unit,
  onStripAll: (Boolean) -> Unit,
  onPcAction: (ControlSlot) -> Unit,
  onPinCommand: (ControlSlot, Int) -> Unit,
  onUnpinSlot: (ControlSlot) -> Unit,
  onToggleHideCommand: (Int) -> Unit,
  onExecuteKillAll: () -> Unit,
  onSendPhrase: (String) -> Unit,
) {
  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current
  val haptics = LocalHapticFeedback.current
  val hapticsEnabled = uiState.prefs.hapticsEnabled
  val context = LocalContext.current

  var editCommandsMode by remember { mutableStateOf(false) }
  var pendingConfirm by remember { mutableStateOf<PendingConfirmAction?>(null) }
  var renamingOutletIndex by remember { mutableStateOf<Int?>(null) }
  var pinningCommand by remember { mutableStateOf<VoiceCommand?>(null) }

  val isOffline =
    uiState.connectionState == ConnectionState.OFFLINE ||
      uiState.connectionState == ConnectionState.UNCONFIGURED

  Column(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Status Chip + Offline / Setup Banner
      item(key = "ctrl_status", contentType = "status_banner") {
        val statusCustomLabel =
          if (uiState.isRemoteMode) {
            when (uiState.connectionState) {
              ConnectionState.ONLINE -> "${s.remoteOnlinePrefix} · ${uiState.prefs.mqttPrefix}"
              ConnectionState.CONNECTING -> s.connConnecting
              ConnectionState.OFFLINE ->
                if (uiState.mqttBrokerConnected && !uiState.mqttHubOnline) s.remoteHubOffline
                else s.remoteBrokerOffline
              ConnectionState.UNCONFIGURED -> s.mqttSettingsTitle
            }
          } else {
            null
          }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            ConnectionStatusChip(
              state = uiState.connectionState,
              ipText = uiState.deviceInfo?.ip ?: uiState.prefs.espHost.removePrefix("http://"),
              customLabel = statusCustomLabel,
              onClick = onOpenSettings,
            )
            if (!uiState.isRemoteMode && uiState.deviceInfo?.wake?.isNotBlank() == true) {
              Surface(
                shape = CircleShape,
                color = ext.chip,
              ) {
                Text(
                  text = "${s.wakeLabel}: ${uiState.deviceInfo.wake}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }
          }

          AnimatedVisibility(visible = uiState.connectionState == ConnectionState.UNCONFIGURED) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.primaryContainer,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    if (uiState.isRemoteMode) s.remoteSetupBannerTitle else s.setupBannerTitle,
                    style = MaterialTheme.typography.titleSmall,
                  )
                  Text(
                    if (uiState.isRemoteMode) s.remoteSetupBannerDesc else s.setupBannerDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Spacer(Modifier.width(8.dp))
                Button(
                  onClick = onOpenSettings,
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                  modifier = Modifier.testTag("banner_configure_ip_button"),
                ) {
                  Text(if (uiState.isRemoteMode) s.settingsTitle.split(" ").first() else s.setIpBtn)
                }
              }
            }
          }

          AnimatedVisibility(visible = uiState.connectionState == ConnectionState.OFFLINE) {
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = ext.badSoft,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  Icons.Rounded.WarningAmber,
                  contentDescription = null,
                  tint = ext.badText,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = if (uiState.isRemoteMode) s.remoteOfflineBanner else s.offlineBanner,
                  style = MaterialTheme.typography.bodyMedium,
                  color = ext.badText,
                  modifier = Modifier.weight(1f),
                )
                TextButton(
                  onClick = onOpenSettings,
                  contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                  Text(
                    text = if (uiState.isRemoteMode) "MQTT" else s.ipBtnShort,
                    color = ext.badText,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
            }
          }
        }
      }

      // Section 1: Devices (2x2 Tactile Rocker Switches + Center Relay 1/2 Toggle)
      item(key = "ctrl_devices", contentType = "devices_grid") {
        SectionCard(title = s.devicesTitle) {
          val devices = ControlDeviceKey.entries
          val ceilOn = uiState.deviceLiveStates[ControlDeviceKey.CEIL]?.isOn == true
          val ringOn = uiState.deviceLiveStates[ControlDeviceKey.RING]?.isOn == true
          val anyRelayOn = ceilOn || ringOn
          var spinCount by remember { mutableStateOf(0) }
          val iconRotation by animateFloatAsState(
            targetValue = spinCount * 180f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "relay_swap_spin",
          )

          Box(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              for (rowIndex in 0..1) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  for (colIndex in 0..1) {
                    val dev = devices[rowIndex * 2 + colIndex]
                    val hasCommand = uiState.resolvedSlots.containsKey(dev.onSlot)
                    val isToggle = uiState.resolvedSlots.containsKey(dev.offSlot)
                    val liveState = uiState.deviceLiveStates[dev]
                    val effectiveHasAction =
                      hasCommand || liveState?.relayNumber != null
                    val isTracked =
                      isToggle ||
                        liveState?.isOn != null ||
                        (liveState != null && liveState.source != DeviceStateSource.NONE)
                    val isOn =
                      liveState?.isOn ?: (isToggle && (uiState.prefs.trackedDeviceStates[dev.key] == true))
                    val isFlashed = uiState.flashedDevices.contains(dev.key)
                    val isBusy = uiState.busyDevices.contains(dev.key)
                    val canLongPressFlip =
                      isToggle || liveState?.isOn != null || effectiveHasAction

                    RockerSwitchCard(
                      device = dev,
                      title = dev.localizedTitle(s),
                      hasCommand = effectiveHasAction,
                      isTracked = isTracked,
                      isOn = isOn,
                      liveState = liveState,
                      isFlashed = isFlashed,
                      isBusy = isBusy,
                      isOffline = isOffline,
                      onClick = {
                        performHaptic(haptics, hapticsEnabled)
                        onPressDevice(dev)
                      },
                      onLongClick = {
                        if (canLongPressFlip) {
                          performHaptic(haptics, hapticsEnabled, heavy = true)
                          onFlipDeviceState(dev)
                        }
                      },
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
              }
            }

            // Center Circular Button: Toggles Relay 1 & Relay 2 simultaneously
            val centerBg by animateColorAsState(
              targetValue =
                if (anyRelayOn) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
              label = "center_relay_bg",
            )
            val centerIconTint by animateColorAsState(
              targetValue =
                if (anyRelayOn) Color.White
                else MaterialTheme.colorScheme.primary,
              label = "center_relay_tint",
            )
            Surface(
              shape = CircleShape,
              color = centerBg,
              shadowElevation = 6.dp,
              border = BorderStroke(3.dp, MaterialTheme.colorScheme.surface),
              modifier =
                Modifier
                  .align(Alignment.Center)
                  .size(52.dp)
                  .alpha(if (isOffline) 0.55f else 1f)
                  .clip(CircleShape)
                  .clickable(enabled = !uiState.isTogglingRelays) {
                    performHaptic(haptics, hapticsEnabled, heavy = true)
                    spinCount++
                    onToggleRelays()
                  }
                  .testTag("toggle_relays_center_button"),
            ) {
              Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
              ) {
                Icon(
                  imageVector = Icons.Rounded.SwapHoriz,
                  contentDescription = stringResource(R.string.cd_toggle_relays),
                  tint = centerIconTint,
                  modifier =
                    Modifier
                      .size(24.dp)
                      .graphicsLayer { rotationZ = iconRotation },
                )
              }
            }
          }
        }
      }

      // Section 1.5: Clap Control Quick Toggle (Local Wi-Fi /api/clap)
      item(key = "ctrl_clap", contentType = "clap_toggle") {
        val clap = uiState.clapStatus
        val clapInteractive = !uiState.isRemoteMode && !isOffline && clap != null
        ClapControlCard(
          title = s.v63.clapControlTitle,
          statusLabel =
            when {
              uiState.isRemoteMode -> s.remoteLocalOnlyNotice
              clap == null -> "—"
              clap.isEnabled -> s.v63.clapOnStatus
              else -> s.v63.clapOffStatus
            },
          isOn = clap?.isEnabled == true && !uiState.isRemoteMode && !isOffline,
          isInteractive = clapInteractive,
          onClick = {
            performHaptic(haptics, hapticsEnabled)
            onToggleClap()
          },
        )
      }

      // Section 2: Power Strip Module
      item(key = "ctrl_strip", contentType = "strip_card") {
        val strip = uiState.activeStripStatus
        val stripLive = (strip?.on == true) && (uiState.isDirectStripMode || !isOffline)
        val activeCount = if (stripLive) strip?.o?.count { it.isOn } ?: 0 else 0
        val totalWatts = if (stripLive) strip?.o?.sumOf { it.w.toDouble() } ?: 0.0 else 0.0
        val voltage = strip?.v ?: 0f

        val stripState =
          when {
            uiState.isDirectStripMode ->
              if (stripLive) ConnectionState.ONLINE else ConnectionState.CONNECTING
            isOffline -> ConnectionState.OFFLINE
            strip == null -> ConnectionState.CONNECTING
            strip.on -> ConnectionState.ONLINE
            else -> ConnectionState.OFFLINE
          }

        SectionCard(
          title = s.powerStripTitle,
          headerTrailing = {
            ConnectionStatusChip(
              state = stripState,
              ipText = null,
            )
          },
        ) {
          // 2x2 Recessed Well of Outlets
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = ext.well,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(6.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              for (rowIdx in 0..1) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  for (colIdx in 0..1) {
                    val idx = rowIdx * 2 + colIdx
                    val outlet = strip?.o?.getOrNull(idx)
                    val isOn = outlet?.isOn == true
                    val pending = uiState.pendingOutlets[idx]
                    val isPending =
                      pending != null &&
                        (System.currentTimeMillis() - pending.timestampMs) < 4000L &&
                        isOn != pending.wantOn
                    val outletName = uiState.prefs.outletNames[idx] ?: "${s.outletDefaultPrefix} ${idx + 1}"

                    ControlOutletTile(
                      index = idx,
                      name = outletName,
                      isLive = stripLive,
                      hasData = strip != null,
                      isOn = isOn,
                      isPending = isPending,
                      watts = outlet?.w ?: 0f,
                      onClick = {
                        performHaptic(haptics, hapticsEnabled)
                        onToggleOutlet(idx)
                      },
                      onLongClick = {
                        performHaptic(haptics, hapticsEnabled, heavy = true)
                        renamingOutletIndex = idx
                      },
                      modifier = Modifier.weight(1f),
                    )
                  }
                }
              }
            }
          }

          // 3-Column Meter Summary
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .border(
                  width = 0.dp,
                  color = Color.Transparent,
                ),
          ) {
            MeterCell(
              value = if (stripLive) "$activeCount / 4" else "—",
              label = s.activeLabel,
              modifier = Modifier.weight(1f),
            )
            Box(
              modifier =
                Modifier
                  .height(30.dp)
                  .width(1.dp)
                  .background(MaterialTheme.colorScheme.outline)
                  .align(Alignment.CenterVertically),
            )
            MeterCell(
              value =
                if (stripLive) {
                  if (totalWatts < 100.0) String.format(Locale.US, "%.1f W", totalWatts)
                  else "${Math.round(totalWatts)} W"
                } else "—",
              label = s.powerLabel,
              modifier = Modifier.weight(1f),
            )
            Box(
              modifier =
                Modifier
                  .height(30.dp)
                  .width(1.dp)
                  .background(MaterialTheme.colorScheme.outline)
                  .align(Alignment.CenterVertically),
            )
            MeterCell(
              value = if (stripLive && voltage > 0f) String.format(Locale.US, "%.1f V", voltage) else "—",
              label = s.voltageLabel,
              modifier = Modifier.weight(1f),
            )
          }

          Spacer(Modifier.height(4.dp))
          Text(
            text = s.longPressRenameHint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Button(
              onClick = {
                performHaptic(haptics, hapticsEnabled)
                onStripAll(true)
              },
              enabled = stripLive,
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.weight(1f).height(44.dp).testTag("strip_all_on_button"),
            ) {
              Text(s.allOn, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(
              onClick = {
                performHaptic(haptics, hapticsEnabled, heavy = true)
                pendingConfirm = PendingConfirmAction.STRIP_ALL_OFF
              },
              enabled = stripLive,
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.weight(1f).height(44.dp).testTag("strip_all_off_button"),
            ) {
              Text(s.allOff, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      }

      // Section 3: PC Quick Controls & Command Pinning
      item(key = "ctrl_commands", contentType = "commands_card") {
        SectionCard(
          title = s.commandsSectionTitle,
          headerTrailing = {
            TextButton(
              onClick = { editCommandsMode = !editCommandsMode },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.testTag("control_edit_commands_button"),
            ) {
              Icon(
                Icons.Rounded.Edit,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(if (editCommandsMode) s.doneBtn else s.editBtn)
            }
          },
        ) {
          Text(
            s.pcControlsLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 6.dp),
          )

          Surface(
            shape = RoundedCornerShape(16.dp),
            color = ext.well,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(6.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              val pcButtons = listOf(
                Triple(ControlSlot.PC_ON, s.pcOn, ext.ok),
                Triple(ControlSlot.PC_OFF, s.pcOff, ext.bad),
                Triple(ControlSlot.PC_SLEEP, s.pcSleep, ext.warn),
              )
              pcButtons.forEach { (slot, label, accentColor) ->
                val isBound = uiState.resolvedSlots.containsKey(slot)
                val isSent = uiState.flashedPcSlot == slot
                val enabled = isBound && !isOffline

                PcKeycapButton(
                  label = label,
                  isSleep = slot == ControlSlot.PC_SLEEP,
                  accentColor = accentColor,
                  isSent = isSent,
                  isEnabled = enabled,
                  onClick = {
                    when (slot) {
                      ControlSlot.PC_OFF -> {
                        performHaptic(haptics, hapticsEnabled, heavy = true)
                        pendingConfirm = PendingConfirmAction.PC_OFF
                      }
                      ControlSlot.PC_SLEEP -> {
                        performHaptic(haptics, hapticsEnabled, heavy = true)
                        pendingConfirm = PendingConfirmAction.PC_SLEEP
                      }
                      else -> {
                        performHaptic(haptics, hapticsEnabled)
                        onPcAction(slot)
                      }
                    }
                  },
                  modifier = Modifier.weight(1f).testTag("pc_button_${slot.key}"),
                )
              }
            }
          }

          AnimatedVisibility(visible = editCommandsMode) {
            Column(
              modifier = Modifier.padding(top = 10.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (uiState.commands.isEmpty()) {
                Text(
                  s.noCommandsShort,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              } else {
                val grouped = uiState.commands.groupBy { it.cat.ifBlank { "General" } }
                grouped.forEach { (category, list) ->
                  Text(
                    text = category,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  list.chunked(2).forEach { pair ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                      pair.forEach { cmd ->
                        val pinnedSlot =
                          uiState.resolvedSlots.entries.firstOrNull { it.value == cmd.id }?.key
                        val isHidden = uiState.prefs.hiddenCommandIds.contains(cmd.id)
                        Surface(
                          shape = RoundedCornerShape(12.dp),
                          color = MaterialTheme.colorScheme.background,
                          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                          modifier =
                            Modifier
                              .weight(1f)
                              .alpha(if (isHidden) 0.48f else 1f)
                              .clip(RoundedCornerShape(12.dp))
                              .clickable { pinningCommand = cmd }
                              .testTag("pin_tile_${cmd.id}"),
                        ) {
                          Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                              text = cmd.name,
                              style = MaterialTheme.typography.titleSmall,
                              textDecoration = if (isHidden) TextDecoration.LineThrough else null,
                              maxLines = 2,
                              overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                              text =
                                buildString {
                                  if (pinnedSlot != null) append("${s.pinnedLabel}: ${pinnedSlot.label} · ")
                                  append(if (isHidden) s.hiddenLabel else s.visibleLabel)
                                },
                              style = MaterialTheme.typography.labelSmall,
                              color = MaterialTheme.colorScheme.onSurfaceVariant,
                              maxLines = 2,
                              overflow = TextOverflow.Ellipsis,
                            )
                          }
                        }
                      }
                      if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                  }
                }
              }
            }
          }
        }
      }

      // Section 4: Everything OFF Kill Switch
      item(key = "ctrl_kill_switch", contentType = "kill_button") {
        Button(
          onClick = {
            performHaptic(haptics, hapticsEnabled, heavy = true)
            if (isOffline) {
              onExecuteKillAll()
            } else {
              pendingConfirm = PendingConfirmAction.EVERYTHING_OFF
            }
          },
          enabled = !uiState.isKillingAll,
          shape = RoundedCornerShape(14.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = ext.badSoft,
              contentColor = ext.badText,
            ),
          border = BorderStroke(1.dp, ext.badText.copy(alpha = 0.4f)),
          modifier =
            Modifier
              .fillMaxWidth()
              .height(56.dp)
              .testTag("everything_off_button"),
        ) {
          Icon(
            Icons.Rounded.PowerSettingsNew,
            contentDescription = stringResource(R.string.cd_everything_off),
            modifier = Modifier.size(22.dp),
          )
          Spacer(Modifier.width(8.dp))
          Text(
            text = if (uiState.isKillingAll) s.turningEverythingOff else s.everythingOff,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }

    // Floating Assistant Text Input Bar (isolated state so typing doesn't recompose LazyColumn)
    AssistantInputBar(
      placeholder = s.phrasePlaceholder,
      hapticsEnabled = hapticsEnabled,
      onSendPhrase = onSendPhrase,
    )
  }

  // Confirmation Dialog for Everything OFF, Strip All OFF, PC OFF, and PC Sleep
  pendingConfirm?.let { action ->
    val (title, body, confirmLabel, btnBg, btnFg, tag) =
      when (action) {
        PendingConfirmAction.EVERYTHING_OFF ->
          ConfirmDialogConfig(
            title = s.killConfirmTitle,
            body = s.killConfirmBody,
            confirmLabel = s.killConfirmYes,
            containerColor = ext.bad,
            contentColor = Color.White,
            testTag = "confirm_everything_off",
          )
        PendingConfirmAction.STRIP_ALL_OFF ->
          ConfirmDialogConfig(
            title = s.stripAllOffConfirmTitle,
            body = s.stripAllOffConfirmBody,
            confirmLabel = s.stripAllOffConfirmYes,
            containerColor = ext.bad,
            contentColor = Color.White,
            testTag = "confirm_strip_all_off",
          )
        PendingConfirmAction.PC_OFF ->
          ConfirmDialogConfig(
            title = s.pcOffConfirmTitle,
            body = s.pcOffConfirmBody,
            confirmLabel = s.pcOffConfirmYes,
            containerColor = ext.bad,
            contentColor = Color.White,
            testTag = "confirm_pc_off",
          )
        PendingConfirmAction.PC_SLEEP ->
          ConfirmDialogConfig(
            title = s.pcSleepConfirmTitle,
            body = s.pcSleepConfirmBody,
            confirmLabel = s.pcSleepConfirmYes,
            containerColor = ext.warn,
            contentColor = Color(0xFF1F1600),
            testTag = "confirm_pc_sleep",
          )
      }

    AlertDialog(
      onDismissRequest = { pendingConfirm = null },
      title = { Text(title) },
      text = { Text(body) },
      confirmButton = {
        Button(
          onClick = {
            val confirmedAction = action
            pendingConfirm = null
            val executeConfirmedAction = {
              when (confirmedAction) {
                PendingConfirmAction.EVERYTHING_OFF -> onExecuteKillAll()
                PendingConfirmAction.STRIP_ALL_OFF -> onStripAll(false)
                PendingConfirmAction.PC_OFF -> onPcAction(ControlSlot.PC_OFF)
                PendingConfirmAction.PC_SLEEP -> onPcAction(ControlSlot.PC_SLEEP)
              }
            }

            if (uiState.prefs.biometricLockEnabled) {
              val act = context.findFragmentActivity()
              if (act != null && BiometricAuthHelper.canAuthenticate(act)) {
                BiometricAuthHelper.authenticate(
                  activity = act,
                  title = s.smart.biometricAuthPromptTitle,
                  subtitle = title,
                  onSuccess = executeConfirmedAction,
                  onFailure = { err ->
                    Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                  },
                )
              } else {
                executeConfirmedAction()
              }
            } else {
              executeConfirmedAction()
            }
          },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = btnBg,
              contentColor = btnFg,
            ),
          modifier = Modifier.testTag(tag),
        ) {
          Text(confirmLabel, fontWeight = FontWeight.Bold)
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingConfirm = null }) { Text(s.cancel) }
      },
    )
  }

  renamingOutletIndex?.let { idx ->
    RenameOutletDialog(
      outletIndex = idx,
      currentName = uiState.prefs.outletNames[idx].orEmpty(),
      onDismiss = { renamingOutletIndex = null },
      onConfirm = { newName ->
        onRenameOutlet(idx, newName)
        renamingOutletIndex = null
      },
    )
  }

  pinningCommand?.let { cmd ->
    val currentSlot = uiState.resolvedSlots.entries.firstOrNull { it.value == cmd.id }?.key
    val isHidden = uiState.prefs.hiddenCommandIds.contains(cmd.id)
    PinCommandDialog(
      command = cmd,
      currentSlot = currentSlot,
      isHidden = isHidden,
      onDismiss = { pinningCommand = null },
      onPinSlot = { slot ->
        onPinCommand(slot, cmd.id)
        pinningCommand = null
      },
      onUnpinSlot = { slot ->
        onUnpinSlot(slot)
        pinningCommand = null
      },
      onToggleHide = {
        onToggleHideCommand(cmd.id)
        pinningCommand = null
      },
    )
  }
}

@Composable
private fun ClapControlCard(
  title: String,
  statusLabel: String,
  isOn: Boolean,
  isInteractive: Boolean,
  onClick: () -> Unit,
) {
  val ext = LocalVoiceHubColors.current
  val cardBg by animateColorAsState(
    targetValue = if (isOn) ext.onSoft else MaterialTheme.colorScheme.surface,
    label = "clap_card_bg",
  )
  val borderColor by animateColorAsState(
    targetValue =
      if (isOn) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
      else MaterialTheme.colorScheme.outline,
    label = "clap_card_border",
  )
  val trackColor by animateColorAsState(
    targetValue = if (isOn) ext.ok else ext.well,
    label = "clap_switch_track",
  )
  val thumbOffset by animateDpOffset(isOn)

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = cardBg,
    border = BorderStroke(1.dp, borderColor),
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
        .alpha(if (isInteractive) 1f else 0.6f)
        .clip(RoundedCornerShape(14.dp))
        .clickable(onClick = onClick)
        .testTag("control_clap_card"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      val iconBrush =
        if (isOn) Brush.verticalGradient(listOf(ext.capOnBottom, ext.capOnTop))
        else Brush.verticalGradient(listOf(ext.capTop, ext.capBottom))
      Box(
        modifier =
          Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(iconBrush)
            .border(
              width = 0.75.dp,
              color =
                if (isOn) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
              shape = RoundedCornerShape(12.dp),
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.GraphicEq,
          contentDescription = stringResource(R.string.cd_clap_control),
          tint = if (isOn) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(22.dp),
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = statusLabel,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = if (isOn) FontWeight.Bold else FontWeight.Normal,
          color =
            if (isOn) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      // Animated tactile pill toggle
      Box(
        modifier =
          Modifier
            .size(width = 50.dp, height = 28.dp)
            .clip(CircleShape)
            .background(trackColor)
            .border(
              width = 1.dp,
              color = if (isOn) ext.ok else MaterialTheme.colorScheme.outline,
              shape = CircleShape,
            )
            .padding(3.dp)
            .testTag("control_clap_switch"),
        contentAlignment = Alignment.CenterStart,
      ) {
        Box(
          modifier =
            Modifier
              .offset(x = thumbOffset.dp)
              .size(22.dp)
              .shadow(2.dp, CircleShape)
              .clip(CircleShape)
              .background(Color.White),
        )
      }
    }
  }
}

@Composable
private fun animateDpOffset(isOn: Boolean) =
  animateFloatAsState(
    targetValue = if (isOn) 22f else 0f,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "clap_thumb_offset",
  )

@Composable
private fun SectionCard(
  title: String,
  headerTrailing: @Composable (() -> Unit)? = null,
  content: @Composable () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        headerTrailing?.invoke()
      }
      content()
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RockerSwitchCard(
  device: ControlDeviceKey,
  title: String,
  hasCommand: Boolean,
  isTracked: Boolean,
  isOn: Boolean,
  liveState: DeviceLiveState?,
  isFlashed: Boolean,
  isBusy: Boolean,
  isOffline: Boolean,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current
  val density = LocalDensity.current.density
  val activeVisual = isOn || isFlashed
  val disabledVisual = !hasCommand || isOffline

  val cardBg by
    animateColorAsState(
      targetValue = if (activeVisual) ext.onSoft else MaterialTheme.colorScheme.background,
      label = "rcard_bg",
    )
  val borderColor by
    animateColorAsState(
      targetValue =
        if (activeVisual) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.outline,
      label = "rcard_border",
    )

  val busyTilt =
    if (isBusy) {
      val busyPulse = rememberInfiniteTransition(label = "busy_nudge")
      val tilt by
        busyPulse.animateFloat(
          initialValue = -6f,
          targetValue = 6f,
          animationSpec = infiniteRepeatable(tween(300), RepeatMode.Reverse),
          label = "busy_tilt",
        )
      tilt
    } else {
      0f
    }

  val capRotationX by
    animateFloatAsState(
      targetValue =
        when {
          isBusy -> busyTilt
          activeVisual -> -16f
          else -> 16f
        },
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "cap_rot_x",
    )

  val statusLabel =
    when {
      !hasCommand -> s.statusUnbound
      isTracked -> if (isOn) s.statusOn else s.statusOff
      isFlashed -> s.statusSent
      else -> s.statusSend
    }

  val badgeText =
    when {
      !hasCommand -> null
      liveState?.relayNumber != null -> "R${liveState.relayNumber}"
      device == ControlDeviceKey.TV || device == ControlDeviceKey.AC ->
        when (liveState?.source) {
          DeviceStateSource.STRIP -> {
            val w = liveState.watts
            if (w != null && w >= 1f) "${w.toInt()}W" else s.sourceStripLabel
          }
          DeviceStateSource.LOG -> s.sourceLogLabel
          DeviceStateSource.MANUAL -> s.sourceManualLabel
          else -> null
        }
      else -> null
    }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = cardBg,
    border = BorderStroke(1.dp, borderColor),
    modifier =
      modifier
        .alpha(if (disabledVisual) 0.55f else 1f)
        .clip(RoundedCornerShape(14.dp))
        .combinedClickable(
          onClick = onClick,
          onLongClick = onLongClick,
        )
        .testTag("rocker_card_${device.key}"),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 16.dp, horizontal = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      // Recessed Rocker Well
      Box(
        modifier =
          Modifier
            .size(width = 82.dp, height = 114.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ext.well)
            .padding(6.dp),
      ) {
        // 3D Rocker Cap
        val capBrush =
          if (activeVisual) {
            Brush.verticalGradient(listOf(ext.capOnBottom, ext.capOnTop))
          } else {
            Brush.verticalGradient(listOf(ext.capTop, ext.capBottom))
          }
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .graphicsLayer {
                rotationX = capRotationX
                cameraDistance = 12f * density
              }
              .clip(RoundedCornerShape(12.dp))
              .border(
                width = 0.75.dp,
                color =
                  if (activeVisual) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                  else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
                shape = RoundedCornerShape(12.dp),
              )
              .background(capBrush),
          contentAlignment = if (activeVisual) Alignment.TopCenter else Alignment.BottomCenter,
        ) {
          Box(
            modifier =
              Modifier
                .padding(10.dp)
                .size(width = 24.dp, height = 4.dp)
                .clip(CircleShape)
                .background(
                  if (activeVisual) Color.White.copy(alpha = 0.85f)
                  else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                ),
          )
        }
      }

      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Text(
          text = statusLabel,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = if (activeVisual) FontWeight.Bold else FontWeight.Normal,
          color =
            if (activeVisual) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
        if (!badgeText.isNullOrBlank()) {
          val isLiveHwBadge =
            liveState?.source == DeviceStateSource.RELAY || liveState?.source == DeviceStateSource.STRIP
          Surface(
            shape = CircleShape,
            color =
              when {
                activeVisual && isLiveHwBadge -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                else -> MaterialTheme.colorScheme.surface
              },
            border =
              BorderStroke(
                width = 0.75.dp,
                color =
                  if (activeVisual && isLiveHwBadge) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                  else MaterialTheme.colorScheme.outline,
              ),
          ) {
            Text(
              text = badgeText,
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
              fontFamily =
                if (liveState?.relayNumber != null || liveState?.source == DeviceStateSource.STRIP) {
                  JetBrainsMonoFontFamily
                } else {
                  MaterialTheme.typography.labelSmall.fontFamily
                },
              color =
                if (activeVisual && isLiveHwBadge) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ControlOutletTile(
  index: Int,
  name: String,
  isLive: Boolean,
  hasData: Boolean,
  isOn: Boolean,
  isPending: Boolean,
  watts: Float,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ext = LocalVoiceHubColors.current
  val s = LocalAppStrings.current
  val active = isLive && isOn
  val brush =
    if (active) Brush.verticalGradient(listOf(ext.capOnBottom, ext.capOnTop))
    else Brush.verticalGradient(listOf(ext.capTop, ext.capBottom))

  val stateWord =
    when {
      isPending -> s.statusExecuting
      !hasData -> "—"
      !isLive -> s.statusUnavailable
      isOn -> s.statusOn
      else -> s.statusOff
    }

  val wattsText =
    if (active) {
      if (watts < 100f) String.format(Locale.US, "%.1f W", watts)
      else "${Math.round(watts)} W"
    } else " "

  Box(
    modifier =
      modifier
        .height(94.dp)
        .alpha(if (isLive) 1f else 0.58f)
        .clip(RoundedCornerShape(12.dp))
        .background(brush)
        .then(
          if (active) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
          else Modifier,
        )
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)
        .padding(12.dp)
        .testTag("control_outlet_$index"),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = name,
          style = MaterialTheme.typography.titleSmall,
          color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(4.dp))
        Box(
          modifier =
            Modifier
              .size(9.dp)
              .background(
                color =
                  if (active) ext.ok
                  else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                shape = CircleShape,
              ),
        )
      }
      Spacer(Modifier.weight(1f))
      Text(
        text = stateWord,
        fontSize = 15.5.sp,
        fontWeight = FontWeight.Bold,
        color =
          when {
            isPending -> MaterialTheme.colorScheme.primary
            active -> Color.White
            else -> MaterialTheme.colorScheme.onSurfaceVariant
          },
      )
      Text(
        text = wattsText,
        style = MaterialTheme.typography.labelSmall,
        color = if (active) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun MeterCell(
  value: String,
  label: String,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.padding(vertical = 2.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = value,
      fontFamily = JetBrainsMonoFontFamily,
      fontWeight = FontWeight.Bold,
      fontSize = 15.sp,
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun PcKeycapButton(
  label: String,
  isSleep: Boolean,
  accentColor: Color,
  isSent: Boolean,
  isEnabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ext = LocalVoiceHubColors.current
  val brush =
    if (isSent) Brush.verticalGradient(listOf(ext.capOnBottom, ext.capOnTop))
    else Brush.verticalGradient(listOf(ext.capTop, ext.capBottom))

  Box(
    modifier =
      modifier
        .height(74.dp)
        .alpha(if (isEnabled) 1f else 0.55f)
        .clip(RoundedCornerShape(12.dp))
        .background(brush)
        .then(
          if (isSent) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
          else Modifier,
        )
        .clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        imageVector = if (isSleep) Icons.Rounded.Bedtime else Icons.Rounded.PowerSettingsNew,
        contentDescription = "PC $label",
        tint = if (isSent) Color.White else accentColor,
        modifier = Modifier.size(24.dp),
      )
      Text(
        text = label,
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        color = if (isSent) Color.White else MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
private fun AssistantInputBar(
  placeholder: String,
  hapticsEnabled: Boolean,
  onSendPhrase: (String) -> Unit,
) {
  val context = LocalContext.current
  val s = LocalAppStrings.current
  val haptics = LocalHapticFeedback.current
  var assistantPhrase by remember { mutableStateOf("") }
  var isInlineListening by remember { mutableStateOf(false) }
  var activeRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

  DisposableEffect(Unit) {
    onDispose {
      runCatching {
        activeRecognizer?.cancel()
        activeRecognizer?.destroy()
      }
      activeRecognizer = null
    }
  }

  val startInlineSpeechRecognizer: () -> Unit = {
    if (SpeechRecognizer.isRecognitionAvailable(context)) {
      runCatching {
        activeRecognizer?.destroy()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        activeRecognizer = recognizer
        recognizer.setRecognitionListener(
          object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
              isInlineListening = true
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
              isInlineListening = false
            }

            override fun onError(error: Int) {
              isInlineListening = false
              runCatching { recognizer.destroy() }
              if (activeRecognizer === recognizer) activeRecognizer = null
              if (error != SpeechRecognizer.ERROR_CLIENT && error != SpeechRecognizer.ERROR_NO_MATCH) {
                Toast.makeText(context, s.smart.micNotAvailable, Toast.LENGTH_SHORT).show()
              }
            }

            override fun onResults(results: Bundle?) {
              isInlineListening = false
              val spokenText =
                results
                  ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                  ?.firstOrNull()
                  ?.trim()
              if (!spokenText.isNullOrBlank()) {
                performHaptic(haptics, hapticsEnabled)
                assistantPhrase = spokenText
                onSendPhrase(spokenText)
              }
              runCatching { recognizer.destroy() }
              if (activeRecognizer === recognizer) activeRecognizer = null
            }

            override fun onPartialResults(partialResults: Bundle?) {}

            override fun onEvent(eventType: Int, params: Bundle?) {}
          },
        )
        val recognizerIntent =
          Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
          }
        isInlineListening = true
        recognizer.startListening(recognizerIntent)
      }.onFailure {
        isInlineListening = false
        Toast.makeText(context, s.smart.micNotAvailable, Toast.LENGTH_SHORT).show()
      }
    } else {
      Toast.makeText(context, s.smart.micNotAvailable, Toast.LENGTH_SHORT).show()
    }
  }

  val speechLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
      if (result.resultCode == Activity.RESULT_OK) {
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spokenText = matches?.firstOrNull()?.trim()
        if (!spokenText.isNullOrBlank()) {
          performHaptic(haptics, hapticsEnabled)
          assistantPhrase = spokenText
          onSendPhrase(spokenText)
        }
      }
    }

  val launchSpeechInput: () -> Unit = {
    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PROMPT, s.smart.micPromptText)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
      }
    val canResolveActivity =
      runCatching { intent.resolveActivity(context.packageManager) != null }.getOrDefault(false)
    if (canResolveActivity) {
      val launched = runCatching { speechLauncher.launch(intent) }.isSuccess
      if (!launched) {
        startInlineSpeechRecognizer()
      }
    } else {
      startInlineSpeechRecognizer()
    }
  }

  val permissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
      if (isGranted) {
        launchSpeechInput()
      } else {
        Toast.makeText(context, s.smart.micPermissionRequired, Toast.LENGTH_SHORT).show()
      }
    }

  val onMicClick: () -> Unit = {
    performHaptic(haptics, hapticsEnabled)
    if (isInlineListening) {
      isInlineListening = false
      runCatching {
        activeRecognizer?.stopListening()
        activeRecognizer?.cancel()
        activeRecognizer?.destroy()
      }
      activeRecognizer = null
    } else {
      val hasPermission =
        ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

      if (hasPermission) {
        launchSpeechInput()
      } else {
        runCatching { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
          .onFailure {
            Toast.makeText(context, s.smart.micPermissionRequired, Toast.LENGTH_SHORT).show()
          }
      }
    }
  }

  if (isInlineListening) {
    AlertDialog(
      onDismissRequest = {
        isInlineListening = false
        runCatching {
          activeRecognizer?.cancel()
          activeRecognizer?.destroy()
        }
        activeRecognizer = null
      },
      icon = {
        Icon(
          Icons.Rounded.Mic,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(32.dp),
        )
      },
      title = { Text(s.smart.micListening, style = MaterialTheme.typography.titleMedium) },
      text = {
        Text(
          s.smart.micPromptText,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            isInlineListening = false
            runCatching {
              activeRecognizer?.cancel()
              activeRecognizer?.destroy()
            }
            activeRecognizer = null
          },
        ) {
          Text(s.cancel)
        }
      },
    )
  }

  Surface(
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp),
    tonalElevation = 3.dp,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = assistantPhrase,
        onValueChange = { assistantPhrase = it },
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions =
          KeyboardActions(
            onSend = {
              if (assistantPhrase.isNotBlank()) {
                performHaptic(haptics, hapticsEnabled)
                onSendPhrase(assistantPhrase)
                assistantPhrase = ""
              }
            },
          ),
        colors =
          OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.background,
            unfocusedContainerColor = MaterialTheme.colorScheme.background,
          ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.weight(1f).testTag("assistant_phrase_input"),
      )
      IconButton(
        onClick = onMicClick,
        modifier =
          Modifier
            .size(48.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .testTag("assistant_phrase_mic"),
      ) {
        Icon(
          Icons.Rounded.Mic,
          contentDescription = s.smart.micBtnContentDesc,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
      }
      Button(
        onClick = {
          if (assistantPhrase.isNotBlank()) {
            performHaptic(haptics, hapticsEnabled)
            onSendPhrase(assistantPhrase)
            assistantPhrase = ""
          }
        },
        enabled = assistantPhrase.isNotBlank(),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 14.dp),
        modifier = Modifier.height(48.dp).testTag("assistant_phrase_send"),
      ) {
        Icon(
          Icons.AutoMirrored.Rounded.Send,
          contentDescription = stringResource(R.string.cd_send_phrase),
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}
