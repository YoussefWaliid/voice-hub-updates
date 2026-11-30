package com.example.data.model

import androidx.compose.runtime.Immutable
import com.squareup.moshi.JsonClass

enum class StripConnectionMode {
  ESP32_HUB,
  DIRECT_LAN,
}

enum class StripLayoutMode {
  GRID_2X2,
  SOCKET_BAR,
}

enum class StripSubRoute {
  NONE,
  SETTINGS,
  ENERGY,
  SCHEDULES,
  SMART_TIMER,
  AUTO_TIMERS,
  AUTOMATIONS,
  VOLTAGE_PROT,
  CURRENT_PROT,
  ROOMS,
  SAFETY_LOCK,
  ALERTS,
}

enum class RoomIconKey {
  GRID,
  BRIEFCASE,
  COUCH,
  BED,
  BOLT,
  FLOWER,
}

@Immutable
@JsonClass(generateAdapter = true)
data class StripRoom(
  val id: String,
  val name: String,
  val icon: RoomIconKey = RoomIconKey.GRID,
  val outletIndices: List<Int> = emptyList(),
)

@Immutable
@JsonClass(generateAdapter = true)
data class StripSchedule(
  val id: String,
  val outletIndex: Int = 0, // -1 = all outlets, 0..3 = specific outlet
  val turnOn: Boolean = true,
  val hour: Int = 8,
  val minute: Int = 0,
  val repeatWeekly: Boolean = true,
  val daysOfWeek: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7), // Calendar.SUNDAY(1)..SATURDAY(7)
  val enabled: Boolean = true,
  val label: String = "",
  val lastTriggeredKey: String = "",
)

@Immutable
@JsonClass(generateAdapter = true)
data class SmartTimerOutletConfig(
  val outletIndex: Int,
  val enabled: Boolean = false,
  val activeHours: List<Int> = emptyList(), // 0..23
)

@Immutable
@JsonClass(generateAdapter = true)
data class AutoTimerRule(
  val outletIndex: Int,
  val enabled: Boolean = false,
  val afterMinutes: Int = 30,
  val turnOffOnExpire: Boolean = true,
)

enum class PowerCondition {
  DROPS_BELOW,
  RISES_ABOVE,
}

enum class AutomationAction {
  NOTIFY_ONLY,
  SWITCH_OFF,
  NOTIFY_AND_SWITCH_OFF,
}

@Immutable
@JsonClass(generateAdapter = true)
data class PowerAutomationRule(
  val id: String,
  val outletIndex: Int = 0,
  val condition: PowerCondition = PowerCondition.DROPS_BELOW,
  val thresholdWatts: Float = 5f,
  val heldMinutes: Int = 10,
  val action: AutomationAction = AutomationAction.NOTIFY_ONLY,
  val enabled: Boolean = true,
  val label: String = "",
)

@Immutable
@JsonClass(generateAdapter = true)
data class VoltageProtectionConfig(
  val enabled: Boolean = false,
  val minVolts: Float = 175f,
  val maxVolts: Float = 255f,
)

@Immutable
@JsonClass(generateAdapter = true)
data class CurrentProtectionConfig(
  val enabled: Boolean = false,
  val maxAmps: Float = 13f,
)

@Immutable
@JsonClass(generateAdapter = true)
data class DailyEnergyRecord(
  val dateKey: String, // yyyy-MM-dd
  val outletKwh: List<Double> = listOf(0.0, 0.0, 0.0, 0.0),
) {
  val totalKwh: Double get() = outletKwh.sum()
}

@Immutable
@JsonClass(generateAdapter = true)
data class StripAlertEvent(
  val id: Long,
  val timestampMs: Long,
  val title: String,
  val detail: String,
  val isWarning: Boolean = false,
  val unread: Boolean = true,
)

@Immutable
@JsonClass(generateAdapter = true)
data class StripFeatureConfig(
  val connectionMode: StripConnectionMode = StripConnectionMode.ESP32_HUB,
  val layoutMode: StripLayoutMode = StripLayoutMode.GRID_2X2,
  val stripName: String = "Outlet LG",
  val doubleTapGuard: Boolean = false,
  val lockedTargets: List<Int> = emptyList(), // -1 = master hub button, 0..3 = outlets
  val keepHubOutletOnInEverythingOff: Boolean = true,
  val hubOutletIndex: Int = 3, // 0-based index 3 = 4th outlet (Hub)
  val confirmOffOutlets: List<Int> = emptyList(), // 0..3 outlets prompting before turn-off while ON
  val tariffEgpPerKwh: Double = 1.0,
  val rooms: List<StripRoom> = emptyList(),
  val schedules: List<StripSchedule> = emptyList(),
  val smartTimers: List<SmartTimerOutletConfig> = List(4) { SmartTimerOutletConfig(outletIndex = it) },
  val autoTimers: List<AutoTimerRule> = List(4) { AutoTimerRule(outletIndex = it) },
  val powerAutomations: List<PowerAutomationRule> = emptyList(),
  val voltageProtection: VoltageProtectionConfig = VoltageProtectionConfig(),
  val currentProtection: CurrentProtectionConfig = CurrentProtectionConfig(),
  val dailyEnergyHistory: List<DailyEnergyRecord> = emptyList(),
  val alerts: List<StripAlertEvent> = emptyList(),
)

@Immutable
data class DirectStripServerState(
  val isListening: Boolean = false,
  val phoneIp: String = "",
  val port: Int = 10086,
  val isConnected: Boolean = false,
  val stripModel: String = "",
  val stripMac: String = "",
  val stripFw: String = "",
  val connectedSinceMs: Long = 0L,
  val lastTelemetryMs: Long = 0L,
  val stripStatus: StripStatus? = null,
  val rawFrame: String = "",
  val lastError: String = "",
  val lastClientIp: String = "",
  val lastRxNote: String = "",
)
