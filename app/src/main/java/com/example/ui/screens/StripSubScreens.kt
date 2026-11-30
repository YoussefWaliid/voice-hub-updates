package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Bed
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ElectricMeter
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PriceChange
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DailyEnergyRecord
import com.example.data.model.DeviceStateInference
import com.example.data.model.RoomIconKey
import com.example.data.model.StripRoom
import com.example.data.model.StripSubRoute
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalVoiceHubColors
import com.example.ui.viewmodel.EnergyCostCalculator
import com.example.ui.viewmodel.VoiceHubUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun StripSubHeader(
  eyebrow: String,
  title: String,
  onBack: () -> Unit,
  trailing: @Composable (() -> Unit)? = null,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      shape = CircleShape,
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      modifier =
        Modifier
          .size(48.dp)
          .clip(CircleShape)
          .clickable(onClick = onBack)
          .testTag("strip_sub_back"),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = "Back",
          modifier = Modifier.size(20.dp),
        )
      }
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = eyebrow,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    trailing?.invoke()
  }
}

@Composable
fun StripSettingsSubScreen(
  uiState: VoiceHubUiState,
  onBack: () -> Unit,
  onNavigate: (StripSubRoute) -> Unit,
  onRequestRenameStrip: () -> Unit,
  onRequestRenameOutlets: () -> Unit,
  onFetchRaw: () -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  val strip = uiState.activeStripStatus
  val direct = uiState.directStripState
  val cfg = uiState.stripConfig
  var revealMac by remember { mutableStateOf(false) }

  val macValue =
    when {
      !strip?.mac.isNullOrBlank() -> strip!!.mac
      direct.stripMac.isNotBlank() -> direct.stripMac
      else -> "--"
    }
  val maskedMac =
    if (revealMac || macValue == "--" || macValue.length < 8) macValue
    else "${macValue.take(2)}:••:••:••:${macValue.takeLast(5)}"

  val fwValue =
    when {
      !strip?.fw.isNullOrBlank() -> strip!!.fw
      direct.stripFw.isNotBlank() -> direct.stripFw
      else -> "--"
    }
  val uptimeText =
    if (uiState.isDirectStripMode && direct.isConnected && direct.connectedSinceMs > 0L) {
      val mins = ((System.currentTimeMillis() - direct.connectedSinceMs) / 60_000L).coerceAtLeast(0L)
      "${mins / 60}h ${mins % 60}m"
    } else if (strip != null && strip.on && strip.age >= 0L) {
      "${strip.age}s ago"
    } else {
      "--"
    }

  Column(modifier = Modifier.fillMaxSize()) {
    StripSubHeader(
      eyebrow = s.strip.stripToolsEyebrow,
      title = s.strip.stripToolsTitle,
      onBack = onBack,
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "section_auto") {
        SettingsSectionLabel(s.strip.stripSectionAutomation)
        SettingsGroupCard {
          SettingsRowItem(
            icon = Icons.Rounded.CalendarMonth,
            title = s.strip.stripSubSchedules,
            subtitle = s.strip.stripSubSchedulesDesc,
            badgeText = "${cfg.schedules.count { it.enabled }}",
            onClick = { onNavigate(StripSubRoute.SCHEDULES) },
            testTag = "settings_row_schedules",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          SettingsRowItem(
            icon = Icons.Rounded.Alarm,
            title = s.strip.stripSubSmartTimer,
            subtitle = s.strip.stripSubSmartTimerDesc,
            badgeText = "${cfg.smartTimers.count { it.enabled }}/4",
            onClick = { onNavigate(StripSubRoute.SMART_TIMER) },
            testTag = "settings_row_smart_timer",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          SettingsRowItem(
            icon = Icons.Rounded.HourglassBottom,
            title = s.strip.stripSubAutoTimers,
            subtitle = s.strip.stripSubAutoTimersDesc,
            badgeText = "${cfg.autoTimers.count { it.enabled }}/4",
            onClick = { onNavigate(StripSubRoute.AUTO_TIMERS) },
            testTag = "settings_row_auto_timers",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          SettingsRowItem(
            icon = Icons.Rounded.Tune,
            title = s.strip.stripSubPowerAuto,
            subtitle = s.strip.stripSubPowerAutoDesc,
            badgeText = "${cfg.powerAutomations.count { it.enabled }}",
            onClick = { onNavigate(StripSubRoute.AUTOMATIONS) },
            testTag = "settings_row_automations",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          SettingsRowItem(
            icon = Icons.Rounded.MeetingRoom,
            title = s.strip.stripQuickRooms,
            subtitle = s.strip.stripRoomsSettingsDesc,
            badgeText = "${cfg.rooms.size}",
            onClick = { onNavigate(StripSubRoute.ROOMS) },
            testTag = "settings_row_rooms",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          SettingsRowItem(
            icon = Icons.Rounded.Bolt,
            title = s.strip.stripSubVoltageProt,
            subtitle = s.strip.stripSubVoltageProtDesc,
            badgeText = if (cfg.voltageProtection.enabled) s.strip.enabledWord else s.strip.disabledWord,
            badgeHighlight = cfg.voltageProtection.enabled,
            onClick = { onNavigate(StripSubRoute.VOLTAGE_PROT) },
            testTag = "settings_row_voltage_prot",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          SettingsRowItem(
            icon = Icons.Rounded.Speed,
            title = s.strip.stripSubCurrentProt,
            subtitle = s.strip.stripSubCurrentProtDesc,
            badgeText = if (cfg.currentProtection.enabled) s.strip.enabledWord else s.strip.disabledWord,
            badgeHighlight = cfg.currentProtection.enabled,
            onClick = { onNavigate(StripSubRoute.CURRENT_PROT) },
            testTag = "settings_row_current_prot",
          )
        }
      }

      item(key = "section_energy") {
        SettingsSectionLabel(s.strip.stripSectionEnergy)
        SettingsGroupCard {
          SettingsRowItem(
            icon = Icons.Rounded.ElectricMeter,
            title = s.strip.stripSubEnergyCost,
            subtitle = s.strip.stripSubEnergyCostDesc,
            badgeText = String.format(Locale.US, "%.2f %s", cfg.tariffEgpPerKwh, s.strip.energyTariffBtn),
            onClick = { onNavigate(StripSubRoute.ENERGY) },
            testTag = "settings_row_energy",
          )
        }
      }

      item(key = "section_device") {
        SettingsSectionLabel(s.strip.stripSectionDevice)
        SettingsGroupCard {
          SettingsRowItem(
            icon = Icons.Rounded.Edit,
            title = s.strip.stripSubRenameStrip,
            subtitle = cfg.stripName,
            onClick = onRequestRenameStrip,
            testTag = "settings_row_rename_strip",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          SettingsRowItem(
            icon = Icons.Rounded.Edit,
            title = s.strip.stripSubRenameOutlets,
            subtitle = (0..3).joinToString(" · ") { uiState.prefs.outletNames[it] ?: "${s.outletDefaultPrefix} ${it + 1}" },
            onClick = onRequestRenameOutlets,
            testTag = "settings_row_rename_outlets",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          SettingsRowItem(
            icon = Icons.Rounded.Shield,
            title = s.strip.stripSubTapLock,
            subtitle = s.strip.stripSubTapLockDesc,
            badgeText = if (cfg.doubleTapGuard || cfg.lockedTargets.isNotEmpty()) s.strip.enabledWord else null,
            badgeHighlight = true,
            onClick = { onNavigate(StripSubRoute.SAFETY_LOCK) },
            testTag = "settings_row_safety_lock",
          )
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          InfoKeyValueRow(label = s.uptimeLabel, value = uptimeText)
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          InfoKeyValueRow(label = s.strip.stripFirmwareLabel, value = fwValue)
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(s.strip.stripMacLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = maskedMac,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
              )
              IconButton(
                onClick = { revealMac = !revealMac },
                modifier = Modifier.size(36.dp),
              ) {
                Icon(
                  imageVector = if (revealMac) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                  contentDescription = "Toggle MAC visibility",
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
          HorizontalDivider(color = MaterialTheme.colorScheme.outline)
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = onFetchRaw,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.fillMaxWidth().height(42.dp).testTag("strip_raw_diag_button"),
            ) {
              Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(s.inspectRawFrame, style = MaterialTheme.typography.labelMedium)
            }
            if (!uiState.stripRawDiagnostic.isNullOrBlank()) {
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = uiState.stripRawDiagnostic,
                  fontFamily = JetBrainsMonoFontFamily,
                  fontSize = 11.sp,
                  color = ext.ok,
                  modifier = Modifier.padding(10.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsSectionLabel(text: String) {
  Text(
    text = text,
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 11.sp,
    letterSpacing = 0.8.sp,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
  )
}

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column { content() }
  }
}

@Composable
private fun SettingsRowItem(
  icon: ImageVector,
  title: String,
  subtitle: String,
  badgeText: String? = null,
  badgeHighlight: Boolean = false,
  onClick: () -> Unit,
  testTag: String,
) {
  val ext = LocalVoiceHubColors.current
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 12.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = ext.chip,
      modifier = Modifier.size(36.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
      }
    }
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(
        subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (!badgeText.isNullOrBlank()) {
      Surface(
        shape = CircleShape,
        color = if (badgeHighlight) ext.okSoft else ext.chip,
      ) {
        Text(
          text = badgeText,
          style = MaterialTheme.typography.labelSmall,
          color = if (badgeHighlight) ext.ok else MaterialTheme.colorScheme.primary,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }
    Icon(
      Icons.AutoMirrored.Rounded.KeyboardArrowRight,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
  }
}

@Composable
private fun InfoKeyValueRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(
      text = value,
      fontFamily = JetBrainsMonoFontFamily,
      fontSize = 12.5.sp,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
fun SafetyLockSubScreen(
  uiState: VoiceHubUiState,
  onBack: () -> Unit,
  onSetDoubleTap: (Boolean) -> Unit,
  onToggleLockedTarget: (Int) -> Unit,
  onSetKeepHubOutletOn: (Boolean) -> Unit,
  onToggleConfirmOffOutlet: (Int) -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  val cfg = uiState.stripConfig
  val lockedSet = remember(cfg.lockedTargets) { cfg.lockedTargets.toSet() }
  val confirmOffSet = remember(cfg.confirmOffOutlets) { cfg.confirmOffOutlets.toSet() }

  Column(modifier = Modifier.fillMaxSize()) {
    StripSubHeader(
      eyebrow = s.strip.stripSectionDevice,
      title = s.strip.stripSubTapLock,
      onBack = onBack,
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "hub_protect_card") {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Surface(shape = RoundedCornerShape(10.dp), color = ext.okSoft, modifier = Modifier.size(40.dp)) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = ext.ok)
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(s.strip.hubProtectTitle, style = MaterialTheme.typography.titleSmall)
              Text(
                s.strip.hubProtectDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = cfg.keepHubOutletOnInEverythingOff,
              onCheckedChange = onSetKeepHubOutletOn,
              modifier = Modifier.testTag("safety_keep_hub_outlet_switch"),
            )
          }
        }
      }

      item(key = "double_tap_guard") {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Surface(shape = RoundedCornerShape(10.dp), color = ext.chip, modifier = Modifier.size(40.dp)) {
              Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              }
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(s.strip.stripDoubleTapTitle, style = MaterialTheme.typography.titleSmall)
              Text(
                s.strip.stripDoubleTapDesc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = cfg.doubleTapGuard,
              onCheckedChange = onSetDoubleTap,
              modifier = Modifier.testTag("safety_double_tap_switch"),
            )
          }
        }
      }

      item(key = "confirm_off_outlets_card") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            s.strip.confirmOffSectionTitle,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
          )
          SettingsGroupCard {
            for (idx in 0..3) {
              if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
              val isAutoPc =
                DeviceStateInference.isPcStripOutlet(
                  outletIndex = idx,
                  outletNames = uiState.prefs.outletNames,
                  commands = uiState.commands,
                  resolvedSlots = uiState.resolvedSlots,
                )
              val checked = isAutoPc || (idx in confirmOffSet)
              val name = uiState.prefs.outletNames[idx] ?: "${s.outletDefaultPrefix} ${idx + 1}"
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(
                    Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = if (checked) ext.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(name, style = MaterialTheme.typography.titleSmall)
                  if (isAutoPc) {
                    Surface(shape = RoundedCornerShape(6.dp), color = ext.warn.copy(alpha = 0.14f)) {
                      Text(
                        text = s.strip.confirmOffAutoPcBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.warn,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                      )
                    }
                  }
                }
                Switch(
                  checked = checked,
                  enabled = !isAutoPc,
                  onCheckedChange = { onToggleConfirmOffOutlet(idx) },
                  modifier = Modifier.testTag("confirm_off_target_$idx"),
                )
              }
            }
          }
        }
      }

      item(key = "lock_targets_card") {
        SettingsGroupCard {
          val masterLocked = -1 in lockedSet
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              Icon(
                Icons.Rounded.Lock,
                contentDescription = null,
                tint = if (masterLocked) ext.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
              Text(s.strip.stripMasterButtonLabel, style = MaterialTheme.typography.titleSmall)
            }
            Switch(
              checked = masterLocked,
              onCheckedChange = { onToggleLockedTarget(-1) },
              modifier = Modifier.testTag("lock_target_master"),
            )
          }

          for (idx in 0..3) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            val isLocked = idx in lockedSet
            val name = uiState.prefs.outletNames[idx] ?: "${s.outletDefaultPrefix} ${idx + 1}"
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                  Icons.Rounded.Lock,
                  contentDescription = null,
                  tint = if (isLocked) ext.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(18.dp),
                )
                Text(name, style = MaterialTheme.typography.titleSmall)
              }
              Switch(
                checked = isLocked,
                onCheckedChange = { onToggleLockedTarget(idx) },
                modifier = Modifier.testTag("lock_target_$idx"),
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnergyConsumptionSubScreen(
  uiState: VoiceHubUiState,
  onBack: () -> Unit,
  onSaveTariffAndCurrency: (Double, String) -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  var rangeDays by remember { mutableStateOf(7) }
  var selectedBarIndex by remember { mutableStateOf<Int?>(null) }
  var showTariffDialog by remember { mutableStateOf(false) }

  val records = remember(uiState.stripConfig.dailyEnergyHistory, rangeDays) {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val byDate = uiState.stripConfig.dailyEnergyHistory.associateBy { it.dateKey }
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, -(rangeDays - 1))
    List(rangeDays) {
      val key = fmt.format(cal.time)
      cal.add(Calendar.DAY_OF_YEAR, 1)
      byDate[key] ?: DailyEnergyRecord(dateKey = key)
    }
  }

  val currency = uiState.prefs.energyCurrency
  val totalKwh = records.sumOf { it.totalKwh }
  val avgDayKwh = if (records.isNotEmpty()) totalKwh / records.size else 0.0
  val tariff = uiState.stripConfig.tariffEgpPerKwh
  val totalCost = totalKwh * tariff
  val liveWatts =
    uiState.activeStripStatus
      ?.takeIf { it.on }
      ?.o
      ?.sumOf { it.w.toDouble() }
      ?: 0.0
  val forecast = remember(liveWatts, tariff, records) {
    EnergyCostCalculator.computeForecast(
      liveWatts = liveWatts,
      tariffPerKwh = tariff,
      records = records,
    )
  }
  val perOutletKwh = remember(records) {
    List(4) { idx -> records.sumOf { it.outletKwh.getOrNull(idx) ?: 0.0 } }
  }
  val maxOutletKwh = (perOutletKwh.maxOrNull() ?: 0.0).coerceAtLeast(0.001)

  val energyColor = MaterialTheme.colorScheme.primary
  val costColor = ext.ok

  Column(modifier = Modifier.fillMaxSize()) {
    StripSubHeader(
      eyebrow = s.strip.energyEyebrow,
      title = s.strip.energyTitle,
      onBack = onBack,
      trailing = {
        Surface(
          onClick = { showTariffDialog = true },
          shape = RoundedCornerShape(12.dp),
          color = ext.okSoft,
          border = BorderStroke(1.dp, costColor.copy(alpha = 0.45f)),
          modifier = Modifier.height(40.dp).testTag("energy_tariff_btn"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              Icons.Rounded.PriceChange,
              contentDescription = null,
              tint = costColor,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = "${s.strip.energyTariffBtn}:",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
            Text(
              text = EnergyCostCalculator.formatMoney(tariff, currency),
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 12.5.sp,
              fontWeight = FontWeight.Bold,
              color = costColor,
              maxLines = 1,
            )
          }
        }
      },
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 100.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "range_toggle") {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = ext.well,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            listOf(7 to s.strip.energy7Days, 30 to s.strip.energy30Days, 90 to s.strip.energy90Days).forEach { (days, label) ->
              val sel = rangeDays == days
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .clickable {
                      rangeDays = days
                      selectedBarIndex = null
                    }
                    .testTag("energy_range_$days"),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                  color = if (sel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                )
              }
            }
          }
        }
      }

      item(key = "summary_cards") {
        Row(
          modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          // Total Energy Card
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.weight(1f).fillMaxHeight(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Box(
                  modifier = Modifier.size(26.dp).clip(CircleShape).background(energyColor.copy(alpha = 0.14f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    Icons.Rounded.ElectricBolt,
                    contentDescription = null,
                    tint = energyColor,
                    modifier = Modifier.size(15.dp),
                  )
                }
                Text(
                  text = s.strip.energyTotalUsed,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Text(
                  text = String.format(Locale.US, "%.2f", totalKwh),
                  fontFamily = JetBrainsMonoFontFamily,
                  fontSize = 23.sp,
                  lineHeight = 28.sp,
                  fontWeight = FontWeight.Bold,
                  color = energyColor,
                  maxLines = 1,
                )
                Text(
                  text = "kWh",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = energyColor.copy(alpha = 0.85f),
                  modifier = Modifier.padding(bottom = 3.dp),
                )
              }
              Text(
                text = "${s.strip.energyAvgDay} ${String.format(Locale.US, "%.2f", avgDayKwh)} kWh/d",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          // Estimated Cost Card
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.weight(1f).fillMaxHeight(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Box(
                  modifier = Modifier.size(26.dp).clip(CircleShape).background(costColor.copy(alpha = 0.14f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    Icons.Rounded.Payments,
                    contentDescription = null,
                    tint = costColor,
                    modifier = Modifier.size(15.dp),
                  )
                }
                Text(
                  text = s.strip.energyEstCost,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Text(
                text = EnergyCostCalculator.formatMoney(totalCost, currency),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 23.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                color = costColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${EnergyCostCalculator.formatMoney(tariff, currency)} / kWh",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      item(key = "live_forecast_card") {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth().testTag("energy_forecast_card"),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  Icons.Rounded.Timeline,
                  contentDescription = null,
                  tint = energyColor,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = s.smart.energyLiveProjectionTitle,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Spacer(Modifier.width(8.dp))
              Surface(
                shape = CircleShape,
                color = ext.chip,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline),
              ) {
                Text(
                  text = if (forecast.basedOnHistory) s.smart.energyBasedOnHistory else s.smart.energyBasedOnLiveLoad,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  softWrap = false,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
              }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))

            Row(
              modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              // Left: Current burn rate (Cost per hour)
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                  text = s.smart.energyHourlyRateLabel,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${EnergyCostCalculator.formatMoney(forecast.hourlyCostAtLiveLoad, currency, decimals = 3)}${s.smart.energyPerHourSuffix}",
                  fontFamily = JetBrainsMonoFontFamily,
                  fontSize = 16.sp,
                  lineHeight = 22.sp,
                  fontWeight = FontWeight.Bold,
                  color = costColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Box(
                    modifier = Modifier.size(6.dp).clip(CircleShape).background(energyColor),
                  )
                  Text(
                    text = "${String.format(Locale.US, "%.0f", liveWatts)} W",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                  )
                }
              }

              VerticalDivider(
                modifier = Modifier.fillMaxHeight().padding(vertical = 2.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
              )

              // Right: Est. 30-day bill (Cost per month)
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                  text = s.smart.energyMonthlyForecastLabel,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${EnergyCostCalculator.formatMoney(forecast.projectedMonthlyCost, currency)}${s.smart.energyPerMonthSuffix}",
                  fontFamily = JetBrainsMonoFontFamily,
                  fontSize = 16.sp,
                  lineHeight = 22.sp,
                  fontWeight = FontWeight.Bold,
                  color = costColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Box(
                    modifier = Modifier.size(6.dp).clip(CircleShape).background(energyColor),
                  )
                  Text(
                    text = "${String.format(Locale.US, "%.2f", forecast.projectedDailyKwh)} kWh/d",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                  )
                }
              }
            }
          }
        }
      }

      item(key = "daily_chart") {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(
                  Icons.Rounded.BarChart,
                  contentDescription = null,
                  tint = energyColor,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = s.strip.energyDailyChartTitle,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Spacer(Modifier.width(8.dp))
              val picked = selectedBarIndex?.let { records.getOrNull(it) }
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (picked != null) energyColor.copy(alpha = 0.14f) else ext.well,
              ) {
                Text(
                  text =
                    if (picked != null) "${picked.dateKey.takeLast(5)} · ${String.format(Locale.US, "%.3f kWh", picked.totalKwh)}"
                    else s.strip.energyTapBarHint,
                  style = MaterialTheme.typography.labelSmall,
                  fontFamily = if (picked != null) JetBrainsMonoFontFamily else MaterialTheme.typography.labelSmall.fontFamily,
                  fontWeight = FontWeight.SemiBold,
                  color = if (picked != null) energyColor else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
              }
            }

            val barColor = energyColor.copy(alpha = 0.45f)
            val selectedColor = energyColor
            val mutedLine = MaterialTheme.colorScheme.outline
            val maxVal = (records.maxOfOrNull { it.totalKwh } ?: 0.0).coerceAtLeast(0.05)

            if (totalKwh <= 0.0) {
              Box(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ext.well),
                contentAlignment = Alignment.Center,
              ) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                  modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                  Icon(
                    Icons.Rounded.BarChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(32.dp),
                  )
                  Text(
                    text = s.strip.energyNoHistoryMsg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                  )
                }
              }
            } else {
              Canvas(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .pointerInput(records) {
                      detectTapGestures { offset ->
                        if (records.isNotEmpty() && size.width > 0) {
                          val idx = ((offset.x / size.width) * records.size).toInt().coerceIn(0, records.lastIndex)
                          selectedBarIndex = idx
                        }
                      }
                    },
              ) {
                val n = records.size.coerceAtLeast(1)
                val slotW = size.width / n
                val barW = (slotW * 0.62f).coerceIn(3f, 32f)
                val topPad = 8f
                val chartH = (size.height - topPad - 6f).coerceAtLeast(10f)

                val avgRatio = (avgDayKwh / maxVal).toFloat().coerceIn(0f, 1f)
                val avgY = topPad + chartH * (1f - avgRatio)
                drawLine(
                  color = costColor.copy(alpha = 0.7f),
                  start = Offset(0f, avgY),
                  end = Offset(size.width, avgY),
                  strokeWidth = 2f,
                  pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                )

                records.forEachIndexed { idx, rec ->
                  val ratio = (rec.totalKwh / maxVal).toFloat().coerceIn(0f, 1f)
                  val barH = (chartH * ratio).coerceAtLeast(if (rec.totalKwh > 0.0) 6f else 2f)
                  val x = idx * slotW + (slotW - barW) / 2f
                  val y = topPad + (chartH - barH)
                  val isSelected = selectedBarIndex == idx
                  drawRoundRect(
                    color =
                      when {
                        isSelected -> selectedColor
                        rec.totalKwh > 0.0 -> barColor
                        else -> mutedLine.copy(alpha = 0.45f)
                      },
                    topLeft = Offset(x, y),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(4f, 4f),
                  )
                }
              }
            }
          }
        }
      }

      item(key = "by_outlet") {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
              text = s.strip.energyByOutletTitle,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
            )
            for (idx in 0..3) {
              val name = uiState.prefs.outletNames[idx] ?: "${s.outletDefaultPrefix} ${idx + 1}"
              val kwh = perOutletKwh[idx]
              val cost = kwh * tariff
              val ratio = (kwh / maxOutletKwh).toFloat().coerceIn(0f, 1f)

              Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                  ) {
                    Box(
                      modifier =
                        Modifier
                          .size(24.dp)
                          .clip(CircleShape)
                          .background(energyColor.copy(alpha = 0.14f)),
                      contentAlignment = Alignment.Center,
                    ) {
                      Text(
                        text = "${idx + 1}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = energyColor,
                      )
                    }
                    Text(
                      text = name,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Spacer(Modifier.width(8.dp))
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = String.format(Locale.US, "%.3f kWh", kwh),
                      fontFamily = JetBrainsMonoFontFamily,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Bold,
                      color = energyColor,
                      maxLines = 1,
                    )
                    Text(
                      text = "·",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.outline,
                    )
                    Text(
                      text = EnergyCostCalculator.formatMoney(cost, currency),
                      fontFamily = JetBrainsMonoFontFamily,
                      fontSize = 12.sp,
                      fontWeight = FontWeight.Bold,
                      color = costColor,
                      maxLines = 1,
                    )
                  }
                }
                Box(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .height(7.dp)
                      .clip(CircleShape)
                      .background(ext.well),
                ) {
                  Box(
                    modifier =
                      Modifier
                        .fillMaxWidth(ratio.coerceIn(if (kwh > 0.0) 0.04f else 0f, 1f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                          Brush.horizontalGradient(
                            listOf(energyColor, costColor)
                          )
                        ),
                  )
                }
              }
              if (idx < 3) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
              }
            }
          }
        }
      }
    }
  }

  if (showTariffDialog) {
    var draft by remember(tariff) { mutableStateOf(String.format(Locale.US, "%.2f", tariff)) }
    var draftCurrency by remember(currency) { mutableStateOf(currency) }
    AlertDialog(
      onDismissRequest = { showTariffDialog = false },
      title = { Text(s.strip.energyTariffBtn) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text("${draftCurrency.trim().ifEmpty { "EGP" }} / kWh") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("energy_tariff_input"),
          )
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            EnergyCostCalculator.SUPPORTED_CURRENCIES.forEach { code ->
              FilterChip(
                selected = draftCurrency.equals(code, ignoreCase = true),
                onClick = { draftCurrency = code },
                label = { Text(code, fontFamily = JetBrainsMonoFontFamily) },
                modifier = Modifier.testTag("energy_currency_chip_$code"),
              )
            }
          }
          OutlinedTextField(
            value = draftCurrency,
            onValueChange = { v -> draftCurrency = v.uppercase(Locale.US).take(6) },
            label = { Text(s.smart.energyCurrencyLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("energy_currency_input"),
          )
        }
      },
      confirmButton = {
        Button(onClick = {
          val parsed = draft.toDoubleOrNull()?.coerceAtLeast(0.0) ?: tariff
          onSaveTariffAndCurrency(parsed, draftCurrency.trim().ifEmpty { "EGP" })
          showTariffDialog = false
        }) {
          Text(s.save)
        }
      },
      dismissButton = {
        TextButton(onClick = { showTariffDialog = false }) { Text(s.cancel) }
      },
    )
  }
}

@Composable
fun RoomsSubScreen(
  uiState: VoiceHubUiState,
  onBack: () -> Unit,
  onSaveRoom: (StripRoom) -> Unit,
  onDeleteRoom: (String) -> Unit,
  onSetRoomOutlets: (StripRoom, Boolean) -> Unit,
  onToggleOutlet: (Int) -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  val strip = uiState.activeStripStatus
  val isConnected = strip?.on == true
  var editingRoom by remember { mutableStateOf<StripRoom?>(null) }
  var showEditor by remember { mutableStateOf(false) }

  Scaffold(
    containerColor = Color.Transparent,
    floatingActionButton = {
      FloatingActionButton(
        onClick = {
          editingRoom = null
          showEditor = true
        },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = Color.White,
        modifier = Modifier.testTag("rooms_add_fab"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = s.strip.newRoomBtn)
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      StripSubHeader(
        eyebrow = s.strip.roomsEyebrow,
        title = s.strip.roomsTitle,
        onBack = onBack,
      )

      if (uiState.stripConfig.rooms.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.GridView, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(44.dp))
            Text(s.strip.roomsEmptyTitle, style = MaterialTheme.typography.titleMedium)
            Text(
              s.strip.roomsEmptyDesc,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 84.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(uiState.stripConfig.rooms, key = { it.id }) { room ->
            val roomOutlets = room.outletIndices.distinct().filter { it in 0..3 }
            val onCount = roomOutlets.count { idx -> strip?.o?.getOrNull(idx)?.isOn == true }
            val roomWatts = roomOutlets.sumOf { idx -> (strip?.o?.getOrNull(idx)?.w ?: 0f).toDouble() }.toFloat()
            val progress = if (roomOutlets.isNotEmpty()) onCount.toFloat() / roomOutlets.size else 0f

            Surface(
              shape = RoundedCornerShape(18.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              modifier = Modifier.fillMaxWidth().testTag("room_card_${room.id}"),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Surface(shape = RoundedCornerShape(12.dp), color = ext.chip, modifier = Modifier.size(42.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(roomIconVector(room.icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    }
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(room.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                      text = "${roomOutlets.size} ${s.strip.outletsSectionLabel.lowercase()} · $onCount ${s.statusOn}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Text(
                    text = String.format(Locale.US, "%.1f W", roomWatts),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (onCount > 0 && isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  IconButton(
                    onClick = {
                      editingRoom = room
                      showEditor = true
                    },
                    modifier = Modifier.size(36.dp),
                  ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Edit room", modifier = Modifier.size(18.dp))
                  }
                }

                Box(
                  modifier = Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(ext.well),
                ) {
                  Box(
                    modifier = Modifier.fillMaxWidth(progress).fillMaxHeight().clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                  )
                }

                roomOutlets.forEach { idx ->
                  val outlet = strip?.o?.getOrNull(idx)
                  val active = isConnected && outlet?.isOn == true
                  val oName = uiState.prefs.outletNames[idx] ?: "${s.outletDefaultPrefix} ${idx + 1}"
                  Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline),
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = isConnected) { onToggleOutlet(idx) },
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      DoubleProngSocketBadge(isOn = active, badgeSize = 30.dp)
                      Text(oName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                      Text(
                        text = if (active) String.format(Locale.US, "%.1f W", outlet?.w ?: 0f) else s.statusOff,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedButton(
                    onClick = { onSetRoomOutlets(room, true) },
                    enabled = isConnected,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(42.dp),
                  ) {
                    Text(s.strip.roomAllOn, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                  }
                  OutlinedButton(
                    onClick = { onSetRoomOutlets(room, false) },
                    enabled = isConnected,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(42.dp),
                  ) {
                    Text(s.strip.roomAllOff)
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showEditor) {
    RoomEditorModalSheet(
      initial = editingRoom,
      outletNames = uiState.prefs.outletNames,
      onDismiss = { showEditor = false },
      onSave = { room ->
        onSaveRoom(room)
        showEditor = false
      },
      onDelete = { id ->
        onDeleteRoom(id)
        showEditor = false
      },
    )
  }
}

private fun roomIconVector(key: RoomIconKey): ImageVector =
  when (key) {
    RoomIconKey.GRID -> Icons.Rounded.GridView
    RoomIconKey.BRIEFCASE -> Icons.Rounded.Work
    RoomIconKey.COUCH -> Icons.Rounded.Weekend
    RoomIconKey.BED -> Icons.Rounded.Bed
    RoomIconKey.BOLT -> Icons.Rounded.Bolt
    RoomIconKey.FLOWER -> Icons.Rounded.LocalFlorist
  }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomEditorModalSheet(
  initial: StripRoom?,
  outletNames: Map<Int, String>,
  onDismiss: () -> Unit,
  onSave: (StripRoom) -> Unit,
  onDelete: (String) -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
  var icon by remember(initial) { mutableStateOf(initial?.icon ?: RoomIconKey.GRID) }
  var selectedOutlets by remember(initial) { mutableStateOf(initial?.outletIndices?.toSet() ?: setOf(0)) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(s.strip.editRoomTitle, style = MaterialTheme.typography.titleLarge)
        if (initial != null) {
          IconButton(onClick = { onDelete(initial.id) }) {
            Icon(Icons.Rounded.Delete, contentDescription = s.deleteWord, tint = ext.bad)
          }
        }
      }

      OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        label = { Text(s.strip.roomNameLabel) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("room_name_input"),
      )

      Text(s.strip.iconLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RoomIconKey.entries.forEach { key ->
          val picked = icon == key
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (picked) ext.chip else MaterialTheme.colorScheme.background,
            border = BorderStroke(1.5.dp, if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
            modifier =
              Modifier
                .weight(1f)
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable { icon = key },
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                roomIconVector(key),
                contentDescription = key.name,
                tint = if (picked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      Text(s.strip.outletsSectionLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      for (idx in 0..3) {
        val oName = outletNames[idx] ?: "${s.outletDefaultPrefix} ${idx + 1}"
        val checked = idx in selectedOutlets
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .clickable {
                selectedOutlets = if (checked) selectedOutlets - idx else selectedOutlets + idx
              }
              .padding(vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(
            checked = checked,
            onCheckedChange = {
              selectedOutlets = if (checked) selectedOutlets - idx else selectedOutlets + idx
            },
          )
          Text(oName, style = MaterialTheme.typography.bodyLarge)
        }
      }

      Button(
        onClick = {
          onSave(
            StripRoom(
              id = initial?.id ?: UUID.randomUUID().toString(),
              name = name.trim().ifBlank { s.strip.roomsTitle },
              icon = icon,
              outletIndices = selectedOutlets.sorted(),
            ),
          )
        },
        enabled = name.isNotBlank() && selectedOutlets.isNotEmpty(),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("room_save_button"),
      ) {
        Text(s.save, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
fun AlertsSubScreen(
  uiState: VoiceHubUiState,
  needsNotificationPermission: Boolean,
  onRequestNotificationPermission: () -> Unit,
  onClearAlerts: () -> Unit,
  onBack: () -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  val timeFmt = remember { SimpleDateFormat("MMM d · HH:mm:ss", Locale.getDefault()) }

  Column(modifier = Modifier.fillMaxSize()) {
    StripSubHeader(
      eyebrow = s.strip.alertsEyebrow,
      title = s.strip.alertsTitle,
      onBack = onBack,
      trailing = {
        if (uiState.stripConfig.alerts.isNotEmpty()) {
          IconButton(onClick = onClearAlerts, modifier = Modifier.testTag("alerts_clear_btn")) {
            Icon(Icons.Rounded.DeleteSweep, contentDescription = s.clear)
          }
        }
      },
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (needsNotificationPermission) {
        item(key = "notif_perm") {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Column(modifier = Modifier.weight(1f)) {
                Text(s.strip.stripEnableNotifTitle, style = MaterialTheme.typography.titleSmall)
                Text(s.strip.stripEnableNotifBody, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              Button(onClick = onRequestNotificationPermission) {
                Text(s.strip.stripEnableNotifBtn)
              }
            }
          }
        }
      }

      if (uiState.stripConfig.alerts.isEmpty()) {
        item(key = "empty") {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = s.strip.alertsEmptyMsg,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(18.dp),
            )
          }
        }
      } else {
        items(uiState.stripConfig.alerts, key = { it.id }) { alert ->
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (alert.isWarning) ext.badSoft else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, if (alert.isWarning) ext.bad.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.Top,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = if (alert.isWarning) Icons.Rounded.WarningAmber else Icons.Rounded.NotificationsActive,
                contentDescription = null,
                tint = if (alert.isWarning) ext.bad else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                  Text(alert.title, style = MaterialTheme.typography.titleSmall)
                  Text(
                    text = timeFmt.format(Date(alert.timestampMs)),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Text(alert.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        }
      }
    }
  }
}
