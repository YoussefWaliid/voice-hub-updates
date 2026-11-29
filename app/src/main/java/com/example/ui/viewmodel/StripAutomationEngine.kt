package com.example.ui.viewmodel

import com.example.data.model.AutomationAction
import com.example.data.model.PowerAutomationRule
import com.example.data.model.PowerCondition
import com.example.data.model.SmartTimerOutletConfig
import com.example.data.model.StripFeatureConfig
import com.example.data.model.StripSchedule
import com.example.data.model.StripStatus
import java.util.Calendar
import java.util.Locale

data class StripRuleCommand(
  val outletNumber: Int, // 0 = all, 1..4 = outlet
  val turnOn: Boolean,
  val reasonTitle: String,
  val reasonDetail: String,
  val isWarning: Boolean = false,
  val markScheduleId: String? = null,
  val disableOneTimeScheduleId: String? = null,
  val scheduleMinuteKey: String? = null,
)

data class StripNotificationOnly(
  val title: String,
  val detail: String,
  val isWarning: Boolean = false,
)

data class AutomationEvaluationResult(
  val commands: List<StripRuleCommand> = emptyList(),
  val notifications: List<StripNotificationOnly> = emptyList(),
)

/**
 * Stateful runtime evaluator for Strip schedules, smart 24h timers, auto-timers,
 * power threshold automations, voltage protection, and current protection.
 */
class StripAutomationEngine {

  private val prevOutletOn = arrayOfNulls<Boolean>(4)
  private val autoTimerStartedAtMs = arrayOfNulls<Long>(4)
  private val autoTimerFired = BooleanArray(4)

  private val powerCondSinceMs = mutableMapOf<String, Long>()
  private val powerRuleLastFiredMs = mutableMapOf<String, Long>()

  private var lastVoltageBadAtMs: Long? = null
  private var lastVoltageTrippedAtMs: Long? = null
  private val currentBadSinceMs = arrayOfNulls<Long>(4)
  private val currentTrippedAtMs = arrayOfNulls<Long>(4)

  private val lastSmartHourKey = arrayOfNulls<String>(4)

  fun resetTimersForOutlet(outletIndex: Int) {
    if (outletIndex in 0..3) {
      autoTimerStartedAtMs[outletIndex] = null
      autoTimerFired[outletIndex] = false
    }
  }

  fun evaluateTelemetry(
    strip: StripStatus?,
    config: StripFeatureConfig,
    outletNames: Map<Int, String>,
    nowMs: Long = System.currentTimeMillis(),
  ): AutomationEvaluationResult {
    if (strip == null || !strip.on) {
      return AutomationEvaluationResult()
    }

    val commands = mutableListOf<StripRuleCommand>()
    val notifications = mutableListOf<StripNotificationOnly>()

    fun nameFor(idx: Int): String = outletNames[idx] ?: "Outlet ${idx + 1}"

    // 1. Voltage Protection (requires valid voltage readout > 0 and two consecutive out-of-range frames >= 1.5s)
    if (config.voltageProtection.enabled && strip.v > 0f && strip.o.any { it.isOn }) {
      val vp = config.voltageProtection
      val outOfRange = strip.v < vp.minVolts || strip.v > vp.maxVolts
      if (outOfRange) {
        val badSince = lastVoltageBadAtMs ?: nowMs.also { lastVoltageBadAtMs = it }
        val lastTripped = lastVoltageTrippedAtMs
        if (nowMs - badSince >= 1_500L && (lastTripped == null || nowMs - lastTripped >= 30_000L)) {
          lastVoltageTrippedAtMs = nowMs
          lastVoltageBadAtMs = null
          commands +=
            StripRuleCommand(
              outletNumber = 0,
              turnOn = false,
              reasonTitle = "Voltage Protection Tripped",
              reasonDetail =
                String.format(
                  Locale.US,
                  "Mains %.1fV outside %.0f–%.0fV safe band. All outlets turned OFF.",
                  strip.v,
                  vp.minVolts,
                  vp.maxVolts,
                ),
              isWarning = true,
            )
        }
      } else {
        lastVoltageBadAtMs = null
      }
    } else {
      lastVoltageBadAtMs = null
    }

    val effVolts = if (strip.v > 0f) strip.v else 220f

    // 2. Current Protection + Auto-Timers + Power Automations per outlet
    for (idx in 0..3) {
      val outlet = strip.o.getOrNull(idx) ?: continue
      val amps = if (outlet.isOn) outlet.w / effVolts else 0f

      // Current Protection
      if (config.currentProtection.enabled && outlet.isOn && amps > config.currentProtection.maxAmps) {
        val started = currentBadSinceMs[idx] ?: nowMs.also { currentBadSinceMs[idx] = it }
        val lastTripped = currentTrippedAtMs[idx]
        if (nowMs - started >= 1_500L && (lastTripped == null || nowMs - lastTripped >= 20_000L)) {
          currentTrippedAtMs[idx] = nowMs
          currentBadSinceMs[idx] = null
          commands +=
            StripRuleCommand(
              outletNumber = idx + 1,
              turnOn = false,
              reasonTitle = "Current Overload · ${nameFor(idx)}",
              reasonDetail =
                String.format(
                  Locale.US,
                  "Draw reached %.2fA (limit %.1fA). Outlet turned OFF.",
                  amps,
                  config.currentProtection.maxAmps,
                ),
              isWarning = true,
            )
        }
      } else {
        currentBadSinceMs[idx] = null
      }

      // Auto-Timer (count time since outlet transitioned ON, or since enabled while ON)
      val autoRule = config.autoTimers.firstOrNull { it.outletIndex == idx }
      val wasOn = prevOutletOn[idx]
      prevOutletOn[idx] = outlet.isOn

      if (autoRule != null && autoRule.enabled && autoRule.turnOffOnExpire) {
        if (outlet.isOn) {
          if (wasOn == false || autoTimerStartedAtMs[idx] == null) {
            autoTimerStartedAtMs[idx] = nowMs
            autoTimerFired[idx] = false
          }
          val started = autoTimerStartedAtMs[idx] ?: nowMs
          val targetMs = autoRule.afterMinutes.coerceAtLeast(1) * 60_000L
          if (!autoTimerFired[idx] && nowMs - started >= targetMs) {
            autoTimerFired[idx] = true
            commands +=
              StripRuleCommand(
                outletNumber = idx + 1,
                turnOn = false,
                reasonTitle = "Auto-Timer · ${nameFor(idx)}",
                reasonDetail = "Turned OFF after ${autoRule.afterMinutes} min timer.",
              )
          }
        } else {
          autoTimerStartedAtMs[idx] = null
          autoTimerFired[idx] = false
        }
      } else {
        autoTimerStartedAtMs[idx] = null
        autoTimerFired[idx] = false
      }
    }

    // 3. Power Threshold Automations
    config.powerAutomations.filter { it.enabled }.forEach { rule ->
      evaluatePowerRule(rule, strip, nameFor(rule.outletIndex), nowMs, commands, notifications)
    }

    return AutomationEvaluationResult(commands = commands, notifications = notifications)
  }

  private fun evaluatePowerRule(
    rule: PowerAutomationRule,
    strip: StripStatus,
    outletName: String,
    nowMs: Long,
    commands: MutableList<StripRuleCommand>,
    notifications: MutableList<StripNotificationOnly>,
  ) {
    val outlet = strip.o.getOrNull(rule.outletIndex) ?: return
    if (!outlet.isOn) {
      powerCondSinceMs.remove(rule.id)
      return
    }
    val matches =
      when (rule.condition) {
        PowerCondition.DROPS_BELOW -> outlet.w < rule.thresholdWatts
        PowerCondition.RISES_ABOVE -> outlet.w > rule.thresholdWatts
      }
    if (!matches) {
      powerCondSinceMs.remove(rule.id)
      return
    }
    val since = powerCondSinceMs.getOrPut(rule.id) { nowMs }
    val heldRequiredMs =
      if (rule.heldMinutes <= 0) 10_000L else rule.heldMinutes * 60_000L
    val lastFired = powerRuleLastFiredMs[rule.id]
    if (nowMs - since >= heldRequiredMs && (lastFired == null || nowMs - lastFired >= 120_000L)) {
      powerRuleLastFiredMs[rule.id] = nowMs
      val ruleTitle = rule.label.ifBlank { outletName }
      val condText =
        when (rule.condition) {
          PowerCondition.DROPS_BELOW -> String.format(Locale.US, "dropped below %.0fW", rule.thresholdWatts)
          PowerCondition.RISES_ABOVE -> String.format(Locale.US, "rose above %.0fW", rule.thresholdWatts)
        }
      when (rule.action) {
        AutomationAction.NOTIFY_ONLY ->
          notifications += StripNotificationOnly(
            title = "Power Alert · $ruleTitle",
            detail = "$outletName power $condText (now ${String.format(Locale.US, "%.1fW", outlet.w)}).",
          )
        AutomationAction.SWITCH_OFF ->
          commands += StripRuleCommand(
            outletNumber = rule.outletIndex + 1,
            turnOn = false,
            reasonTitle = "Automation · $ruleTitle",
            reasonDetail = "$outletName switched OFF ($condText).",
          )
        AutomationAction.NOTIFY_AND_SWITCH_OFF -> {
          commands += StripRuleCommand(
            outletNumber = rule.outletIndex + 1,
            turnOn = false,
            reasonTitle = "Automation · $ruleTitle",
            reasonDetail = "$outletName switched OFF ($condText).",
            isWarning = false,
          )
          notifications += StripNotificationOnly(
            title = "Automation · $ruleTitle",
            detail = "$outletName switched OFF ($condText).",
          )
        }
      }
    }
  }

  fun evaluateClock(
    strip: StripStatus?,
    config: StripFeatureConfig,
    outletNames: Map<Int, String>,
    calendar: Calendar = Calendar.getInstance(),
  ): AutomationEvaluationResult {
    if (strip == null || !strip.on) return AutomationEvaluationResult()
    val commands = mutableListOf<StripRuleCommand>()

    val hour = calendar.get(Calendar.HOUR_OF_DAY)
    val minute = calendar.get(Calendar.MINUTE)
    val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK) // 1..7
    val yearDayKey = "${calendar.get(Calendar.YEAR)}-${calendar.get(Calendar.DAY_OF_YEAR)}"
    val minuteKey = "$yearDayKey-$hour:$minute"
    val hourKey = "$yearDayKey-$hour"

    fun targetLabel(idx: Int): String =
      if (idx < 0) "All Outlets" else (outletNames[idx] ?: "Outlet ${idx + 1}")

    // 1. Schedules
    config.schedules.filter { it.enabled }.forEach { sched: StripSchedule ->
      if (sched.hour == hour && sched.minute == minute && sched.lastTriggeredKey != minuteKey) {
        val dayMatch = !sched.repeatWeekly || sched.daysOfWeek.contains(dayOfWeek)
        if (dayMatch) {
          val outletNum = if (sched.outletIndex < 0) 0 else (sched.outletIndex + 1)
          val actionWord = if (sched.turnOn) "ON" else "OFF"
          commands +=
            StripRuleCommand(
              outletNumber = outletNum,
              turnOn = sched.turnOn,
              reasonTitle = "Schedule · ${sched.label.ifBlank { targetLabel(sched.outletIndex) }}",
              reasonDetail = "${targetLabel(sched.outletIndex)} turned $actionWord at %02d:%02d".format(hour, minute),
              markScheduleId = sched.id,
              disableOneTimeScheduleId = if (!sched.repeatWeekly) sched.id else null,
              scheduleMinuteKey = minuteKey,
            )
        }
      }
    }

    // 2. Smart Timer (24h grid: triggers once on each new hour if state disagrees)
    config.smartTimers.filter { it.enabled }.forEach { smart: SmartTimerOutletConfig ->
      val idx = smart.outletIndex
      if (idx in 0..3 && lastSmartHourKey[idx] != hourKey) {
        lastSmartHourKey[idx] = hourKey
        val shouldBeOn = smart.activeHours.contains(hour)
        val currentlyOn = strip.o.getOrNull(idx)?.isOn == true
        if (currentlyOn != shouldBeOn) {
          commands +=
            StripRuleCommand(
              outletNumber = idx + 1,
              turnOn = shouldBeOn,
              reasonTitle = "Smart Timer · ${targetLabel(idx)}",
              reasonDetail = "Hour %02d:00 rule turned %s %s.".format(hour, targetLabel(idx), if (shouldBeOn) "ON" else "OFF"),
            )
        }
      }
    }

    return AutomationEvaluationResult(commands = commands)
  }

  fun remainingAutoTimerSeconds(outletIndex: Int, config: StripFeatureConfig, nowMs: Long = System.currentTimeMillis()): Int? {
    if (outletIndex !in 0..3) return null
    val rule = config.autoTimers.firstOrNull { it.outletIndex == outletIndex } ?: return null
    if (!rule.enabled) return null
    val started = autoTimerStartedAtMs[outletIndex] ?: return null
    val totalMs = rule.afterMinutes.coerceAtLeast(1) * 60_000L
    val rem = ((started + totalMs - nowMs) / 1000L).toInt()
    return rem.coerceAtLeast(0)
  }
}
