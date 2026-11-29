package com.example.data.model

import androidx.compose.runtime.Immutable
import com.squareup.moshi.JsonClass

enum class StepType(val apiValue: String, val label: String) {
  HTTP("http", "HTTP"),
  WOL("wol", "WOL"),
  IR("ir", "IR"),
  STRIP("strip", "Power Strip"),
  DELAY("delay", "Delay"),
  RELAY("relay", "Relay"),
  CLAP("clap", "Clap");

  companion object {
    fun fromApi(value: String): StepType =
      entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: HTTP
  }
}

@Immutable
@JsonClass(generateAdapter = true)
data class CommandStep(
  val type: String,
  val `val`: String,
)

@Immutable
@JsonClass(generateAdapter = true)
data class VoiceCommand(
  val id: Int = 0,
  val name: String = "",
  val cat: String = "",
  val phrases: List<String> = emptyList(),
  val steps: List<CommandStep> = emptyList(),
)

@Immutable
@JsonClass(generateAdapter = true)
data class SaveCommandRequest(
  val id: Int,
  val name: String,
  val cat: String,
  val phrases: List<String>,
  val steps: List<CommandStep>,
)

@Immutable
@JsonClass(generateAdapter = true)
data class HeardEntry(
  val ok: Boolean = false,
  val t: String = "",
)

@Immutable
@JsonClass(generateAdapter = true)
data class HeardConfig(
  val on: Any? = null,
) {
  val isEnabled: Boolean
    get() = when (on) {
      is Boolean -> on
      is Number -> on.toInt() != 0
      else -> false
    }
}

@Immutable
@JsonClass(generateAdapter = true)
data class StripOutlet(
  val on: Int = 0,
  val w: Float = 0f,
  val wh: Long = 0L,
  val t: Int = 0,
  val ok: Int = 1,
) {
  val isOn: Boolean get() = on != 0
  val isHealthy: Boolean get() = ok != 0
}

@Immutable
@JsonClass(generateAdapter = true)
data class StripStatus(
  val ip: String = "",
  val port: Int = 10086,
  val on: Boolean = false,
  val mac: String = "",
  val fw: String = "",
  val age: Long = -1,
  val v: Float = 0f,
  val o: List<StripOutlet> = List(4) { StripOutlet() },
)

@Immutable
@JsonClass(generateAdapter = true)
data class IrPinConfig(
  val tx: Int = 4,
  val rx: Int = 6,
)

@Immutable
@JsonClass(generateAdapter = true)
data class IrLearnStatus(
  val state: String = "idle",
  val len: Int = 0,
)

@Immutable
@JsonClass(generateAdapter = true)
data class IrSignal(
  val id: Int = 0,
  val name: String = "",
  val khz: Int = 38,
  val rep: Int = 1,
  val len: Int = 0,
)

@Immutable
@JsonClass(generateAdapter = true)
data class DeviceInfo(
  val ip: String = "",
  val rssi: Int = 0,
  val heap: Long = 0L,
  val maxblk: Long = 0L,
  val psram: Long = 0L,
  val up: Long = 0L,
  val wake: String = "",
  val sync: Int = 0,
  val now: String = "",
  val vs: String = "",
  val vsage: Long = 0L,
  val wshort: Long = 0L,
  val wlim: Long = 0L,
  val whit: Long = 0L,
  val r1: Int? = null,
  val r2: Int? = null,
  val relays: List<Int>? = null,
)

@Immutable
@JsonClass(generateAdapter = true)
data class RelayStatus(
  val r1: Int = 0,
  val r2: Int = 0,
)

@Immutable
@JsonClass(generateAdapter = true)
data class ClapStatus(
  val on: Int = 0,
  val p: Float = 1500f,
  val x: Float = 32768f,
  val m2: Int = 1,
  val m3: Int = 2,
  val pk: Float = 0f,
  val hf: Float = 0f,
  val at: Long = -1L,
) {
  val isEnabled: Boolean get() = on != 0
}

@Immutable
@JsonClass(generateAdapter = true)
data class MicStatus(
  val g: Int = 16,
  val v: Int = 12,
  val n: Float = 0f,
  val pk: Float = 0f,
  val gain: Float = 1f,
  val ms: Int = 0,
)

@JsonClass(generateAdapter = true)
data class BackupIrSignal(
  val id: Int,
  val name: String,
  val khz: Int = 38,
  val rep: Int = 1,
  val pulses: List<Int>,
)

@JsonClass(generateAdapter = true)
data class BackupPayload(
  val app: String = "voice-hub",
  val version: Int = 2,
  val exported: String = "",
  val commands: List<VoiceCommand> = emptyList(),
  val ir: List<BackupIrSignal> = emptyList(),
)

enum class ConnectionMode {
  LOCAL,
  REMOTE,
}

enum class ConnectionState {
  UNCONFIGURED,
  CONNECTING,
  ONLINE,
  OFFLINE,
}

@JsonClass(generateAdapter = true)
data class MqttStripPayload(
  val c: Int = 0,
  val o: List<Int> = emptyList(),
  val w: List<Float> = emptyList(),
  val v: Float = 0f,
  val t: List<Int> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class MqttCommandDto(
  val id: Int = 0,
  val name: String = "",
  val cat: String = "",
)

enum class LogLevel(val label: String) {
  ALL("All"),
  ERR("Errors"),
  OK("Success"),
  WAKE("Wake Word"),
  PROC("Processing"),
  SYS("System"),
}

@Immutable
data class LogEntry(
  val id: Long,
  val time: String,
  val message: String,
  val level: LogLevel,
)

enum class ControlSlot(val key: String, val label: String) {
  CEIL_ON("ceil", "Ceiling Light · ON"),
  CEIL_OFF("ceilOff", "Ceiling Light · OFF"),
  RING_ON("ring", "Ring Light · ON"),
  RING_OFF("ringOff", "Ring Light · OFF"),
  TV_ON("tv", "TV · ON"),
  TV_OFF("tvOff", "TV · OFF"),
  AC_ON("ac", "AC · ON"),
  AC_OFF("acOff", "AC · OFF"),
  PC_ON("pcOn", "PC · ON"),
  PC_OFF("pcOff", "PC · OFF"),
  PC_SLEEP("pcSleep", "PC · SLEEP");

  companion object {
    fun fromKey(key: String): ControlSlot? = entries.firstOrNull { it.key == key }
  }
}

enum class ControlDeviceKey(
  val key: String,
  val title: String,
  val onSlot: ControlSlot,
  val offSlot: ControlSlot,
) {
  CEIL("ceil", "Ceiling Light", ControlSlot.CEIL_ON, ControlSlot.CEIL_OFF),
  RING("ring", "Ring Light", ControlSlot.RING_ON, ControlSlot.RING_OFF),
  TV("tv", "TV", ControlSlot.TV_ON, ControlSlot.TV_OFF),
  AC("ac", "AC", ControlSlot.AC_ON, ControlSlot.AC_OFF),
}

object ControlSlotResolver {
  private val rxPc = Regex("\\bpc\\b|كمبيوتر|جيمنج|gaming|حاسب|لاب ?توب", RegexOption.IGNORE_CASE)
  private val rxSleep = Regex("sleep|سليب|نوم|سكون|suspend", RegexOption.IGNORE_CASE)
  private val rxOff = Regex("\\boff\\b|shut ?down|اطفاء|إطفاء|اطفي|أطفي|اقفل|أقفل|اغلاق|إغلاق|ايقاف|إيقاف|وقف", RegexOption.IGNORE_CASE)
  private val rxToggleWord = Regex("on\\s*/\\s*off|toggle|تبديل", RegexOption.IGNORE_CASE)
  private val rxOn = Regex("\\bon\\b|تشغيل|شغل|شغّل|wake|فتح|افتح|start", RegexOption.IGNORE_CASE)
  private val rxTv = Regex("\\btv\\b|تلفزيون|تليفزيون|تلفاز|شاشة", RegexOption.IGNORE_CASE)
  private val rxAc = Regex("\\bac\\b|a/c|تكييف|مكيف|air ?con", RegexOption.IGNORE_CASE)
  private val rxCeil = Regex("ceiling|celling|سقف", RegexOption.IGNORE_CASE)
  private val rxRing = Regex("ring|رينج", RegexOption.IGNORE_CASE)
  private val rxPower = Regex("power|باور|تشغيل|on/off|toggle|\\bon\\b|\\boff\\b|اطفاء|إطفاء", RegexOption.IGNORE_CASE)

  fun resolve(commands: List<VoiceCommand>, pins: Map<ControlSlot, Int>): Map<ControlSlot, Int> {
    val out = mutableMapOf<ControlSlot, Int>()
    val used = mutableSetOf<Int>()

    for (slot in ControlSlot.entries) {
      val id = pins[slot]
      if (id != null && id != -1 && commands.any { it.id == id }) {
        out[slot] = id
        used += id
      }
    }

    fun txt(c: VoiceCommand) = "${c.name} ${c.cat}"

    fun take(
      slot: ControlSlot,
      pred: (VoiceCommand) -> Boolean,
      prefer: Regex? = null,
    ) {
      if (out.containsKey(slot) || pins[slot] == -1) return
      var matches = commands.filter { !used.contains(it.id) && pred(it) }
      if (prefer != null) {
        val preferred = matches.filter { prefer.containsMatchIn(it.name) }
        if (preferred.isNotEmpty()) matches = preferred
      }
      if (matches.isNotEmpty()) {
        val chosen = matches.first().id
        out[slot] = chosen
        used += chosen
      }
    }

    fun pcAction(rx: Regex): (VoiceCommand) -> Boolean = { c ->
      rxPc.containsMatchIn(txt(c)) && rx.containsMatchIn(c.name)
    }

    take(ControlSlot.PC_SLEEP, pcAction(rxSleep))
    take(ControlSlot.PC_OFF, pcAction(rxOff))
    take(ControlSlot.PC_ON, pcAction(rxOn))

    val isOff: (VoiceCommand) -> Boolean = { c ->
      rxOff.containsMatchIn(c.name) && !rxToggleWord.containsMatchIn(c.name)
    }
    val notPc: (VoiceCommand) -> Boolean = { c -> !rxPc.containsMatchIn(txt(c)) }

    val deviceMatchers = listOf(
      Triple(ControlSlot.CEIL_OFF, ControlSlot.CEIL_ON, rxCeil),
      Triple(ControlSlot.RING_OFF, ControlSlot.RING_ON, rxRing),
      Triple(ControlSlot.TV_OFF, ControlSlot.TV_ON, rxTv),
      Triple(ControlSlot.AC_OFF, ControlSlot.AC_ON, rxAc),
    )

    deviceMatchers.forEach { (offSlot, _, rx) ->
      val checkNotPc = offSlot == ControlSlot.CEIL_OFF || offSlot == ControlSlot.RING_OFF
      take(offSlot, { c -> rx.containsMatchIn(txt(c)) && isOff(c) && (!checkNotPc || notPc(c)) })
    }
    deviceMatchers.forEach { (_, onSlot, rx) ->
      val checkNotPc = onSlot == ControlSlot.CEIL_ON || onSlot == ControlSlot.RING_ON
      take(onSlot, { c -> rx.containsMatchIn(txt(c)) && (!checkNotPc || notPc(c)) }, rxPower)
    }

    return out
  }
}

enum class RelayMappingMode {
  AUTO,
  CEIL_1_RING_2,
  RING_1_CEIL_2,
}

enum class DeviceStateSource {
  NONE,
  MANUAL,
  RELAY,
  LOG,
  STRIP,
}

@Immutable
data class DeviceLiveState(
  val isOn: Boolean? = null,
  val source: DeviceStateSource = DeviceStateSource.NONE,
  val relayNumber: Int? = null,
  val watts: Float? = null,
)

val ALLOWED_IR_PINS = listOf(1, 2, 4, 6, 9, 10, 11, 12, 13, 14, 18, 21, 38, 39, 40, 41, 42, 47)
