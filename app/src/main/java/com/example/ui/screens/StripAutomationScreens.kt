package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AutoTimerRule
import com.example.data.model.AutomationAction
import com.example.data.model.CurrentProtectionConfig
import com.example.data.model.PowerAutomationRule
import com.example.data.model.PowerCondition
import com.example.data.model.StripSchedule
import com.example.data.model.VoltageProtectionConfig
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalVoiceHubColors
import com.example.ui.viewmodel.VoiceHubUiState
import java.util.Calendar
import java.util.Locale
import java.util.UUID

private val DayLabels = listOf(
  Calendar.SATURDAY to "Sat",
  Calendar.SUNDAY to "Sun",
  Calendar.MONDAY to "Mon",
  Calendar.TUESDAY to "Tue",
  Calendar.WEDNESDAY to "Wed",
  Calendar.THURSDAY to "Thu",
  Calendar.FRIDAY to "Fri",
)

@Composable
fun SchedulesSubScreen(
  uiState: VoiceHubUiState,
  onBack: () -> Unit,
  onSaveSchedule: (StripSchedule) -> Unit,
  onToggleSchedule: (String, Boolean) -> Unit,
  onDeleteSchedule: (String) -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  var editing by remember { mutableStateOf<StripSchedule?>(null) }
  var showEditor by remember { mutableStateOf(false) }

  Scaffold(
    containerColor = Color.Transparent,
    floatingActionButton = {
      FloatingActionButton(
        onClick = {
          editing = null
          showEditor = true
        },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = Color.White,
        modifier = Modifier.testTag("schedules_add_fab"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = s.strip.newScheduleTitle)
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      StripSubHeader(
        eyebrow = s.strip.schedulesEyebrow,
        title = s.strip.schedulesTitle,
        onBack = onBack,
      )

      if (uiState.stripConfig.schedules.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(44.dp))
            Text(s.strip.schedulesEmptyTitle, style = MaterialTheme.typography.titleMedium)
            Text(
              s.strip.schedulesEmptyDesc,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 84.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(uiState.stripConfig.schedules, key = { it.id }) { sc ->
            val targetName =
              if (sc.outletIndex < 0) s.allOutlets
              else (uiState.prefs.outletNames[sc.outletIndex] ?: "${s.outletDefaultPrefix} ${sc.outletIndex + 1}")
            val daySummary =
              if (!sc.repeatWeekly) s.strip.oneTime
              else if (sc.daysOfWeek.size >= 7) s.strip.repeatWeekly
              else DayLabels.filter { it.first in sc.daysOfWeek }.joinToString(", ") { it.second }

            Surface(
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .clip(RoundedCornerShape(16.dp))
                  .clickable {
                    editing = sc
                    showEditor = true
                  },
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                      text = String.format(Locale.US, "%02d:%02d", sc.hour, sc.minute),
                      fontFamily = JetBrainsMonoFontFamily,
                      fontWeight = FontWeight.Bold,
                      fontSize = 22.sp,
                    )
                    Surface(
                      shape = CircleShape,
                      color = if (sc.turnOn) ext.okSoft else ext.badSoft,
                    ) {
                      Text(
                        text = if (sc.turnOn) s.strip.turnOnWord else s.strip.turnOffWord,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (sc.turnOn) ext.ok else ext.badText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                      )
                    }
                  }
                  Text(
                    text = buildString {
                      append(targetName)
                      append(" · ")
                      append(daySummary)
                      if (sc.label.isNotBlank()) append(" · ${sc.label}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                IconButton(onClick = { onDeleteSchedule(sc.id) }, modifier = Modifier.size(36.dp)) {
                  Icon(Icons.Rounded.Delete, contentDescription = s.deleteWord, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
                Switch(
                  checked = sc.enabled,
                  onCheckedChange = { onToggleSchedule(sc.id, it) },
                )
              }
            }
          }
        }
      }
    }
  }

  if (showEditor) {
    ScheduleEditorModalSheet(
      initial = editing,
      outletNames = uiState.prefs.outletNames,
      onDismiss = { showEditor = false },
      onSave = { sc ->
        onSaveSchedule(sc)
        showEditor = false
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditorModalSheet(
  initial: StripSchedule?,
  outletNames: Map<Int, String>,
  onDismiss: () -> Unit,
  onSave: (StripSchedule) -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  var outletIndex by remember(initial) { mutableStateOf(initial?.outletIndex ?: 0) }
  var turnOn by remember(initial) { mutableStateOf(initial?.turnOn ?: true) }
  var repeatWeekly by remember(initial) { mutableStateOf(initial?.repeatWeekly ?: true) }
  var selectedDays by remember(initial) { mutableStateOf(initial?.daysOfWeek?.toSet() ?: DayLabels.map { it.first }.toSet()) }
  var hour by remember(initial) { mutableStateOf(initial?.hour ?: 8) }
  var minute by remember(initial) { mutableStateOf(initial?.minute ?: 0) }
  var label by remember(initial) { mutableStateOf(initial?.label.orEmpty()) }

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
      Text(s.strip.newScheduleTitle, style = MaterialTheme.typography.titleLarge)

      Text(s.outletLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(
          selected = outletIndex == -1,
          onClick = { outletIndex = -1 },
          label = { Text(s.allOutlets) },
        )
        for (i in 0..3) {
          val oName = outletNames[i] ?: "${s.outletDefaultPrefix} ${i + 1}"
          FilterChip(
            selected = outletIndex == i,
            onClick = { outletIndex = i },
            label = { Text(oName) },
          )
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (turnOn) ext.okSoft else MaterialTheme.colorScheme.background,
          border = BorderStroke(1.5.dp, if (turnOn) ext.ok else MaterialTheme.colorScheme.outline),
          modifier = Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp)).clickable { turnOn = true },
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(s.strip.turnOnWord, fontWeight = FontWeight.Bold, color = if (turnOn) ext.ok else MaterialTheme.colorScheme.onSurface)
          }
        }
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = if (!turnOn) ext.badSoft else MaterialTheme.colorScheme.background,
          border = BorderStroke(1.5.dp, if (!turnOn) ext.bad else MaterialTheme.colorScheme.outline),
          modifier = Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(12.dp)).clickable { turnOn = false },
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(s.strip.turnOffWord, fontWeight = FontWeight.Bold, color = if (!turnOn) ext.badText else MaterialTheme.colorScheme.onSurface)
          }
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = repeatWeekly, onClick = { repeatWeekly = true }, label = { Text(s.strip.repeatWeekly) })
        FilterChip(selected = !repeatWeekly, onClick = { repeatWeekly = false }, label = { Text(s.strip.oneTime) })
      }

      if (repeatWeekly) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          DayLabels.forEach { (calDay, dayText) ->
            val on = calDay in selectedDays
            FilterChip(
              selected = on,
              onClick = {
                selectedDays =
                  if (on && selectedDays.size > 1) selectedDays - calDay
                  else selectedDays + calDay
              },
              label = { Text(dayText) },
            )
          }
        }
      }

      Text(s.strip.timeLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          horizontalArrangement = Arrangement.SpaceEvenly,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TimeStepperBox(
            value = hour,
            onDec = { hour = (hour + 23) % 24 },
            onInc = { hour = (hour + 1) % 24 },
          )
          Text(":", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp)
          TimeStepperBox(
            value = minute,
            onDec = { minute = (minute + 59) % 60 },
            onInc = { minute = (minute + 1) % 60 },
          )
        }
      }

      OutlinedTextField(
        value = label,
        onValueChange = { label = it },
        label = { Text(s.strip.optionalLabel) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      Button(
        onClick = {
          onSave(
            StripSchedule(
              id = initial?.id ?: UUID.randomUUID().toString(),
              outletIndex = outletIndex,
              turnOn = turnOn,
              hour = hour,
              minute = minute,
              repeatWeekly = repeatWeekly,
              daysOfWeek = selectedDays.sorted(),
              enabled = initial?.enabled ?: true,
              label = label.trim(),
            ),
          )
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("schedule_save_btn"),
      ) {
        Text(s.strip.saveScheduleBtn, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
private fun TimeStepperBox(
  value: Int,
  onDec: () -> Unit,
  onInc: () -> Unit,
) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    OutlinedButton(onClick = onDec, shape = CircleShape, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)) {
      Text("-", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
    Text(
      text = String.format(Locale.US, "%02d", value),
      fontFamily = JetBrainsMonoFontFamily,
      fontWeight = FontWeight.Bold,
      fontSize = 24.sp,
    )
    OutlinedButton(onClick = onInc, shape = CircleShape, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(40.dp)) {
      Text("+", fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
fun SmartTimerSubScreen(
  uiState: VoiceHubUiState,
  onBack: () -> Unit,
  onToggleHour: (Int, Int) -> Unit,
  onSetEnabled: (Int, Boolean) -> Unit,
  onSetAllHours: (Int, Boolean) -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  var selectedOutlet by remember { mutableStateOf(0) }
  val timerCfg = uiState.stripConfig.smartTimers.firstOrNull { it.outletIndex == selectedOutlet }
  val activeHours = timerCfg?.activeHours?.toSet() ?: emptySet()
  val enabled = timerCfg?.enabled == true

  Column(modifier = Modifier.fillMaxSize()) {
    StripSubHeader(
      eyebrow = s.strip.smartTimerEyebrow,
      title = s.strip.smartTimerTitle,
      onBack = onBack,
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "outlet_selector") {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          for (i in 0..3) {
            val sel = selectedOutlet == i
            val name = uiState.prefs.outletNames[i] ?: "${s.outletDefaultPrefix} ${i + 1}"
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
              modifier = Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(12.dp)).clickable { selectedOutlet = i },
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                  text = name,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = if (sel) Color.White else MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      item(key = "enable_card") {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
              Column(modifier = Modifier.weight(1f)) {
                Text(uiState.prefs.outletNames[selectedOutlet] ?: "${s.outletDefaultPrefix} ${selectedOutlet + 1}", style = MaterialTheme.typography.titleSmall)
                Text(s.strip.smartTimerHourHint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              Switch(
                checked = enabled,
                onCheckedChange = { onSetEnabled(selectedOutlet, it) },
              )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { onSetAllHours(selectedOutlet, true) },
                modifier = Modifier.weight(1f).height(40.dp),
              ) { Text(s.strip.smartTimerAllOn) }
              OutlinedButton(
                onClick = { onSetAllHours(selectedOutlet, false) },
                modifier = Modifier.weight(1f).height(40.dp),
              ) { Text(s.strip.smartTimerClear) }
            }
          }
        }
      }

      item(key = "hours_grid") {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (row in 0..5) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (col in 0..3) {
                  val h = row * 4 + col
                  val on = h in activeHours
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                    modifier =
                      Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggleHour(selectedOutlet, h) }
                        .testTag("smart_timer_hour_$h"),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text(
                        text = String.format(Locale.US, "%02d:00", h),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp,
                        color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutoTimersSubScreen(
  uiState: VoiceHubUiState,
  onBack: () -> Unit,
  onSaveRule: (AutoTimerRule) -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  val presets = listOf(10, 15, 30, 60, 120)

  Column(modifier = Modifier.fillMaxSize()) {
    StripSubHeader(
      eyebrow = s.strip.autoTimerEyebrow,
      title = s.strip.autoTimerTitle,
      onBack = onBack,
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item(key = "desc") {
        Text(s.strip.autoTimerDesc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }

      items(4, key = { it }) { idx ->
        val rule = uiState.stripConfig.autoTimers.firstOrNull { it.outletIndex == idx } ?: AutoTimerRule(idx)
        val name = uiState.prefs.outletNames[idx] ?: "${s.outletDefaultPrefix} ${idx + 1}"
        val remSec = uiState.autoTimerRemainingSec[idx]

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, if (rule.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.HourglassBottom, contentDescription = null, tint = if (rule.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Column {
                  Text(name, style = MaterialTheme.typography.titleSmall)
                  if (remSec != null) {
                    Text(
                      text = "${s.strip.autoTimerRemainingPrefix} ${remSec / 60}m ${remSec % 60}s",
                      fontFamily = JetBrainsMonoFontFamily,
                      fontSize = 11.sp,
                      color = ext.warn,
                    )
                  }
                }
              }
              Switch(
                checked = rule.enabled,
                onCheckedChange = { onSaveRule(rule.copy(enabled = it)) },
              )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              presets.forEach { mins ->
                FilterChip(
                  selected = rule.afterMinutes == mins,
                  onClick = { onSaveRule(rule.copy(afterMinutes = mins)) },
                  label = { Text("$mins ${s.strip.autoTimerMinutesUnit}") },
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
fun PowerAutomationsSubScreen(
  uiState: VoiceHubUiState,
  onBack: () -> Unit,
  onSaveRule: (PowerAutomationRule) -> Unit,
  onToggleRule: (String, Boolean) -> Unit,
  onDeleteRule: (String) -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  var showEditor by remember { mutableStateOf(false) }

  Scaffold(
    containerColor = Color.Transparent,
    floatingActionButton = {
      FloatingActionButton(
        onClick = { showEditor = true },
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = Color.White,
        modifier = Modifier.testTag("power_auto_add_fab"),
      ) {
        Icon(Icons.Rounded.Add, contentDescription = s.strip.newAutoRuleTitle)
      }
    },
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      StripSubHeader(
        eyebrow = s.strip.powerAutoEyebrow,
        title = s.strip.powerAutoTitle,
        onBack = onBack,
      )

      if (uiState.stripConfig.powerAutomations.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(44.dp))
            Text(s.strip.powerAutoEmptyTitle, style = MaterialTheme.typography.titleMedium)
            Text(s.strip.powerAutoEmptyDesc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 84.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(uiState.stripConfig.powerAutomations, key = { it.id }) { rule ->
            val oName = uiState.prefs.outletNames[rule.outletIndex] ?: "${s.outletDefaultPrefix} ${rule.outletIndex + 1}"
            val condLabel = if (rule.condition == PowerCondition.DROPS_BELOW) s.strip.dropsBelowWord else s.strip.risesAboveWord
            val actLabel =
              when (rule.action) {
                AutomationAction.NOTIFY_ONLY -> s.strip.notifyMeAction
                AutomationAction.SWITCH_OFF -> s.strip.switchOffAction
                AutomationAction.NOTIFY_AND_SWITCH_OFF -> s.strip.notifyAndOffAction
              }

            Surface(
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surface,
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                  Text(
                    text = rule.label.ifBlank { oName },
                    style = MaterialTheme.typography.titleSmall,
                  )
                  Text(
                    text = "$oName · $condLabel ${rule.thresholdWatts.toInt()}W (${rule.heldMinutes} ${s.strip.autoTimerMinutesUnit})",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = actLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                IconButton(onClick = { onDeleteRule(rule.id) }, modifier = Modifier.size(36.dp)) {
                  Icon(Icons.Rounded.Delete, contentDescription = s.deleteWord, modifier = Modifier.size(18.dp))
                }
                Switch(checked = rule.enabled, onCheckedChange = { onToggleRule(rule.id, it) })
              }
            }
          }
        }
      }
    }
  }

  if (showEditor) {
    PowerAutomationEditorSheet(
      outletNames = uiState.prefs.outletNames,
      onDismiss = { showEditor = false },
      onSave = { rule ->
        onSaveRule(rule)
        showEditor = false
      },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PowerAutomationEditorSheet(
  outletNames: Map<Int, String>,
  onDismiss: () -> Unit,
  onSave: (PowerAutomationRule) -> Unit,
) {
  val s = LocalAppStrings.current
  var outletIndex by remember { mutableStateOf(0) }
  var condition by remember { mutableStateOf(PowerCondition.DROPS_BELOW) }
  var wattsDraft by remember { mutableStateOf("5") }
  var heldMinutes by remember { mutableStateOf(10) }
  var action by remember { mutableStateOf(AutomationAction.SWITCH_OFF) }
  var label by remember { mutableStateOf("") }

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
      Text(s.strip.newAutoRuleTitle, style = MaterialTheme.typography.titleLarge)

      Text(s.outletLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0..3) {
          val oName = outletNames[i] ?: "${s.outletDefaultPrefix} ${i + 1}"
          FilterChip(selected = outletIndex == i, onClick = { outletIndex = i }, label = { Text(oName) })
        }
      }

      Text(s.strip.conditionLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
          selected = condition == PowerCondition.DROPS_BELOW,
          onClick = { condition = PowerCondition.DROPS_BELOW },
          label = { Text(s.strip.dropsBelowWord) },
          modifier = Modifier.weight(1f),
        )
        FilterChip(
          selected = condition == PowerCondition.RISES_ABOVE,
          onClick = { condition = PowerCondition.RISES_ABOVE },
          label = { Text(s.strip.risesAboveWord) },
          modifier = Modifier.weight(1f),
        )
      }

      OutlinedTextField(
        value = wattsDraft,
        onValueChange = { wattsDraft = it },
        label = { Text(s.strip.thresholdWattsLabel) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      Text(s.strip.heldForLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(1, 5, 10, 30, 60).forEach { m ->
          FilterChip(
            selected = heldMinutes == m,
            onClick = { heldMinutes = m },
            label = { Text("$m ${s.strip.autoTimerMinutesUnit}") },
          )
        }
      }

      Text(s.actionLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = action == AutomationAction.NOTIFY_ONLY, onClick = { action = AutomationAction.NOTIFY_ONLY }, label = { Text(s.strip.notifyMeAction) })
        FilterChip(selected = action == AutomationAction.SWITCH_OFF, onClick = { action = AutomationAction.SWITCH_OFF }, label = { Text(s.strip.switchOffAction) })
        FilterChip(selected = action == AutomationAction.NOTIFY_AND_SWITCH_OFF, onClick = { action = AutomationAction.NOTIFY_AND_SWITCH_OFF }, label = { Text(s.strip.notifyAndOffAction) })
      }

      OutlinedTextField(
        value = label,
        onValueChange = { label = it },
        label = { Text(s.strip.optionalLabel) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )

      Button(
        onClick = {
          onSave(
            PowerAutomationRule(
              id = UUID.randomUUID().toString(),
              outletIndex = outletIndex,
              condition = condition,
              thresholdWatts = (wattsDraft.toFloatOrNull() ?: 5f).coerceAtLeast(0.5f),
              heldMinutes = heldMinutes,
              action = action,
              enabled = true,
              label = label.trim(),
            ),
          )
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("power_auto_save_btn"),
      ) {
        Text(s.strip.saveRuleBtn, fontWeight = FontWeight.Bold)
      }
    }
  }
}

@Composable
fun VoltageProtectionSubScreen(
  uiState: VoiceHubUiState,
  onBack: () -> Unit,
  onSave: (VoltageProtectionConfig) -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  val curCfg = uiState.stripConfig.voltageProtection
  var enabled by remember(curCfg) { mutableStateOf(curCfg.enabled) }
  var minDraft by remember(curCfg) { mutableStateOf(curCfg.minVolts.toInt().toString()) }
  var maxDraft by remember(curCfg) { mutableStateOf(curCfg.maxVolts.toInt().toString()) }
  val liveVolts = uiState.activeStripStatus?.v ?: 0f

  Column(modifier = Modifier.fillMaxSize()) {
    StripSubHeader(eyebrow = s.strip.stripSectionAutomation, title = s.strip.voltageProtTitle, onBack = onBack)

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Column {
                  Text(s.strip.voltageProtTitle, style = MaterialTheme.typography.titleMedium)
                  Text(
                    text = if (liveVolts > 0f) String.format(Locale.US, "Live: %.1f V", liveVolts) else "Live: --",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
              Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            Text(s.strip.voltageProtDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = minDraft,
                onValueChange = { minDraft = it },
                label = { Text(s.strip.voltageProtMinLabel) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              OutlinedTextField(
                value = maxDraft,
                onValueChange = { maxDraft = it },
                label = { Text(s.strip.voltageProtMaxLabel) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
            }
            Button(
              onClick = {
                val minV = (minDraft.toFloatOrNull() ?: 175f).coerceIn(90f, 220f)
                val maxV = (maxDraft.toFloatOrNull() ?: 255f).coerceIn(minV + 15f, 290f)
                onSave(VoltageProtectionConfig(enabled = enabled, minVolts = minV, maxVolts = maxV))
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().height(46.dp),
            ) {
              Text(s.save, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}

@Composable
fun CurrentProtectionSubScreen(
  uiState: VoiceHubUiState,
  onBack: () -> Unit,
  onSave: (CurrentProtectionConfig) -> Unit,
) {
  val s = LocalAppStrings.current
  val ext = LocalVoiceHubColors.current
  val curCfg = uiState.stripConfig.currentProtection
  var enabled by remember(curCfg) { mutableStateOf(curCfg.enabled) }
  var maxDraft by remember(curCfg) { mutableStateOf(String.format(Locale.US, "%.1f", curCfg.maxAmps)) }
  val strip = uiState.activeStripStatus
  val volts = if (strip != null && strip.v > 0f) strip.v else 220f
  val totalAmps = (strip?.o?.sumOf { it.w.toDouble() }?.toFloat() ?: 0f) / volts

  Column(modifier = Modifier.fillMaxSize()) {
    StripSubHeader(eyebrow = s.strip.stripSectionAutomation, title = s.strip.currentProtTitle, onBack = onBack)

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.Speed, contentDescription = null, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Column {
                  Text(s.strip.currentProtTitle, style = MaterialTheme.typography.titleMedium)
                  Text(
                    text = String.format(Locale.US, "Live: %.2f A", totalAmps),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
              Switch(checked = enabled, onCheckedChange = { enabled = it })
            }
            Text(s.strip.currentProtDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
              value = maxDraft,
              onValueChange = { maxDraft = it },
              label = { Text(s.strip.currentProtMaxLabel) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Button(
              onClick = {
                val maxA = (maxDraft.toFloatOrNull() ?: 13f).coerceIn(1f, 20f)
                onSave(CurrentProtectionConfig(enabled = enabled, maxAmps = maxA))
              },
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().height(46.dp),
            ) {
              Text(s.save, fontWeight = FontWeight.Bold)
            }
          }
        }
      }
    }
  }
}
