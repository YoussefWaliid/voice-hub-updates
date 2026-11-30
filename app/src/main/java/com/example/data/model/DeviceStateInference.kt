package com.example.data.model

sealed class StateActionEffect {
  data class Explicit(val isOn: Boolean) : StateActionEffect()
  data object Toggle : StateActionEffect()
}

data class LogInferenceResult(
  val relayUpdates: Map<Int, Boolean> = emptyMap(),
  val deviceUpdates: Map<ControlDeviceKey, StateActionEffect> = emptyMap(),
  val resetAllToOff: Boolean = false,
)

data class StripInferenceInfo(
  val isOn: Boolean?,
  val watts: Float,
)

object DeviceStateInference {

  private val rxTv = Regex("\\btv\\b|تلفزيون|تليفزيون|تلفاز|شاشة", RegexOption.IGNORE_CASE)
  private val rxAc = Regex("\\bac\\b|a/c|تكييف|مكيف|air ?con", RegexOption.IGNORE_CASE)
  private val rxPc = Regex("\\bpc\\b|computer|desktop|workstation|gaming|rig|كمبيوتر|حاسوب|بي\\s*سي|كيسة|كيسه", RegexOption.IGNORE_CASE)
  private val rxCeil = Regex("ceiling|celling|سقف|سقفي", RegexOption.IGNORE_CASE)
  private val rxRing = Regex("ring|رينج|رنج", RegexOption.IGNORE_CASE)

  fun isPcStripOutlet(
    outletIndex: Int,
    outletNames: Map<Int, String>,
    commands: List<VoiceCommand>,
    resolvedSlots: Map<ControlSlot, Int>,
  ): Boolean {
    if (outletIndex !in 0..3) return false
    val name = outletNames[outletIndex].orEmpty()
    if (name.isNotBlank() && rxPc.containsMatchIn(name)) return true
    val pcCmdIds = listOfNotNull(
      resolvedSlots[ControlSlot.PC_ON],
      resolvedSlots[ControlSlot.PC_OFF],
      resolvedSlots[ControlSlot.PC_SLEEP],
    )
    for (cmdId in pcCmdIds) {
      val cmd = commands.firstOrNull { it.id == cmdId } ?: continue
      for (step in cmd.steps) {
        if (StepType.fromApi(step.type) == StepType.STRIP) {
          val n = step.`val`.substringBefore(':').trim().toIntOrNull()
          if (n == outletIndex + 1) return true
        }
      }
    }
    return false
  }

  fun resolveProtectedHubOutletIndex(config: StripFeatureConfig): Int =
    if (config.keepHubOutletOnInEverythingOff) config.hubOutletIndex.coerceIn(0, 3) else -1

  private val rxOffWord =
    Regex("\\boff\\b|shut ?down|اطفاء|إطفاء|اطفي|أطفي|اقفل|أقفل|اغلاق|إغلاق|ايقاف|إيقاف|وقف|قفل", RegexOption.IGNORE_CASE)
  private val rxOnWord =
    Regex("\\bon\\b|تشغيل|شغل|شغّل|فتح|افتح|start|wake", RegexOption.IGNORE_CASE)
  private val rxToggleWord = Regex("on\\s*/\\s*off|toggle|تبديل|عكس", RegexOption.IGNORE_CASE)

  private val rxErrorLine =
    Regex("\\b(error|fail|failed|not found|not recognized|unable|timeout|overflow)\\b|فشل|خطأ|غير معروف", RegexOption.IGNORE_CASE)

  private val rxRelayLine =
    Regex("relay\\s*[/#: ]*\\s*([12])\\s*(?:->|:|=|to|is)?\\s*(on|off|1|0|true|false)", RegexOption.IGNORE_CASE)

  private val rxSentIrLine =
    Regex("sent\\s+ir\\s*:\\s*(.+?)(?:\\s*\\(\\d+\\s*pulses\\))?$", RegexOption.IGNORE_CASE)

  private val rxExecLine =
    Regex("(?:mqtt\\s+run|executed(?:\\s+command)?|running(?:\\s+command)?|voice\\s+cmd|run\\s+cmd|matched)\\s*:\\s*(.+)$", RegexOption.IGNORE_CASE)

  private val rxTranscribedLine =
    Regex("(?:transcribed|heard|say)\\s*:\\s*[\"']?(.+?)[\"']?$", RegexOption.IGNORE_CASE)

  private val rxEverythingOff =
    Regex("everything\\s+off|turn\\s+all\\s+off|اطفي\\s+الكل|إطفاء\\s+الكل", RegexOption.IGNORE_CASE)

  /**
   * Resolves which hardware relay (1 or 2) corresponds to Ceiling Light and Ring Light.
   * Priority:
   * 1. Explicit user override in Settings (CEIL_1_RING_2 or RING_1_CEIL_2)
   * 2. Detected `relay` steps inside the commands bound to CEIL/RING (or name-matched commands)
   * 3. Previously cached auto-detected relays (so Remote MQTT mode remembers local steps)
   * 4. Default (CEIL -> Relay 1, RING -> Relay 2)
   */
  fun resolveRelayMapping(
    mode: RelayMappingMode,
    commands: List<VoiceCommand>,
    resolvedSlots: Map<ControlSlot, Int>,
    cachedRelays: Map<String, Int>,
  ): Map<ControlDeviceKey, Int> {
    return when (mode) {
      RelayMappingMode.CEIL_1_RING_2 ->
        mapOf(ControlDeviceKey.CEIL to 1, ControlDeviceKey.RING to 2)
      RelayMappingMode.RING_1_CEIL_2 ->
        mapOf(ControlDeviceKey.CEIL to 2, ControlDeviceKey.RING to 1)
      RelayMappingMode.AUTO -> {
        val detectedCeil =
          detectRelayForDevice(ControlDeviceKey.CEIL, commands, resolvedSlots)
            ?: cachedRelays[ControlDeviceKey.CEIL.key]?.takeIf { it == 1 || it == 2 }
        val detectedRing =
          detectRelayForDevice(ControlDeviceKey.RING, commands, resolvedSlots)
            ?: cachedRelays[ControlDeviceKey.RING.key]?.takeIf { it == 1 || it == 2 }

        val finalCeil =
          detectedCeil
            ?: if (detectedRing == 1) 2 else 1
        val finalRing =
          detectedRing
            ?: if (finalCeil == 1) 2 else 1

        mapOf(
          ControlDeviceKey.CEIL to finalCeil,
          ControlDeviceKey.RING to finalRing,
        )
      }
    }
  }

  private fun detectRelayForDevice(
    device: ControlDeviceKey,
    commands: List<VoiceCommand>,
    resolvedSlots: Map<ControlSlot, Int>,
  ): Int? {
    val candidateCmds = buildList {
      resolvedSlots[device.onSlot]?.let { id -> commands.firstOrNull { it.id == id }?.let(::add) }
      resolvedSlots[device.offSlot]?.let { id -> commands.firstOrNull { it.id == id }?.let(::add) }
      val rx = if (device == ControlDeviceKey.CEIL) rxCeil else rxRing
      commands.filterTo(this) { cmd -> rx.containsMatchIn("${cmd.name} ${cmd.cat}") }
    }
    for (cmd in candidateCmds) {
      for (step in cmd.steps) {
        if (StepType.fromApi(step.type) == StepType.RELAY) {
          val n = parseRelayNumberFromStep(step.`val`)
          if (n == 1 || n == 2) return n
        }
      }
    }
    return null
  }

  fun parseRelayNumberFromStep(stepVal: String): Int? {
    val trimmed = stepVal.trim()
    val num = trimmed.substringBefore(':').trim().toIntOrNull()
    return num?.takeIf { it == 1 || it == 2 }
  }

  fun parseRelayActionFromStep(stepVal: String): Pair<Int, StateActionEffect>? {
    val parts = stepVal.trim().split(':')
    val relayNum = parts.getOrNull(0)?.trim()?.toIntOrNull()?.takeIf { it == 1 || it == 2 } ?: return null
    val act = parts.getOrNull(1)?.trim()?.lowercase().orEmpty()
    val effect =
      when (act) {
        "on", "1", "true" -> StateActionEffect.Explicit(true)
        "off", "0", "false" -> StateActionEffect.Explicit(false)
        "toggle" -> StateActionEffect.Toggle
        else -> return null
      }
    return relayNum to effect
  }

  /**
   * Infers TV and AC active state from smart Power Strip outlets, either by outlet name
   * (e.g. "TV", "التليفزيون", "AC", "التكييف") or by `strip` steps in TV/AC commands.
   */
  fun inferStripDeviceStates(
    commands: List<VoiceCommand>,
    resolvedSlots: Map<ControlSlot, Int>,
    outletNames: Map<Int, String>,
    stripStatus: StripStatus?,
    peakOutletWatts: Map<Int, Float>,
  ): Map<ControlDeviceKey, StripInferenceInfo> {
    if (stripStatus == null || !stripStatus.on) return emptyMap()
    val out = mutableMapOf<ControlDeviceKey, StripInferenceInfo>()

    fun matchDevice(device: ControlDeviceKey, rx: Regex, activeWattThreshold: Float) {
      // 1. Check outlet name match first
      var outletIdx =
        outletNames.entries
          .firstOrNull { (idx, name) -> idx in 0..3 && rx.containsMatchIn(name) }
          ?.key

      // 2. Fallback: check `strip` step inside bound TV/AC command
      if (outletIdx == null) {
        val boundIds = listOfNotNull(resolvedSlots[device.onSlot], resolvedSlots[device.offSlot])
        val cmd = commands.firstOrNull { it.id in boundIds }
        val stripStep = cmd?.steps?.firstOrNull { StepType.fromApi(it.type) == StepType.STRIP }
        val n = stripStep?.`val`?.substringBefore(':')?.trim()?.toIntOrNull()
        if (n != null && n in 1..4) outletIdx = n - 1
      }

      if (outletIdx == null) return
      val outlet = stripStatus.o.getOrNull(outletIdx) ?: return
      val peakW = peakOutletWatts[outletIdx] ?: 0f

      val inferredOn: Boolean? =
        when {
          !outlet.isOn -> false
          outlet.w >= activeWattThreshold -> true
          // Standby detection: if this outlet has drawn active wattage before, < 2.5W means standby OFF
          peakW >= activeWattThreshold && outlet.w < 2.5f -> false
          else -> null // Outlet is powered on but wattage alone is ambiguous; let logs/clicks guide
        }

      if (inferredOn != null) {
        out[device] = StripInferenceInfo(isOn = inferredOn, watts = outlet.w)
      }
    }

    matchDevice(ControlDeviceKey.TV, rxTv, activeWattThreshold = 4.0f)
    matchDevice(ControlDeviceKey.AC, rxAc, activeWattThreshold = 15.0f)
    return out
  }

  /**
   * Parses a single ESP32 Serial Monitor log line for Relay 1/2 states and TV/AC/Light events.
   */
  fun parseLogLine(
    line: String,
    commands: List<VoiceCommand>,
    resolvedSlots: Map<ControlSlot, Int>,
    irSignals: List<IrSignal>,
    relayMapping: Map<ControlDeviceKey, Int>,
  ): LogInferenceResult {
    val msg = line.trim()
    if (msg.isEmpty() || rxErrorLine.containsMatchIn(msg)) return LogInferenceResult()

    val relayUpdates = mutableMapOf<Int, Boolean>()
    val deviceUpdates = mutableMapOf<ControlDeviceKey, StateActionEffect>()

    if (rxEverythingOff.containsMatchIn(msg)) {
      return LogInferenceResult(
        relayUpdates = mapOf(1 to false, 2 to false),
        deviceUpdates =
          ControlDeviceKey.entries.associateWith { StateActionEffect.Explicit(false) },
        resetAllToOff = true,
      )
    }

    // 1. Direct Relay log patterns: "relay 1 -> on", "relay/2: 0", etc.
    rxRelayLine.findAll(msg).forEach { match ->
      val num = match.groupValues[1].toIntOrNull() ?: return@forEach
      val rawState = match.groupValues[2].lowercase()
      val isOn = rawState == "on" || rawState == "1" || rawState == "true"
      relayUpdates[num] = isOn
    }

    // 2. Sent IR log: "Sent IR: TV Power (67 pulses)"
    val irMatch = rxSentIrLine.find(msg)
    if (irMatch != null) {
      val irName = irMatch.groupValues[1].trim()
      val matchedSig = irSignals.firstOrNull { it.name.equals(irName, ignoreCase = true) }
      if (matchedSig != null) {
        val byCmd = inferFromCommandsUsingIr(matchedSig.id, commands, resolvedSlots)
        deviceUpdates.putAll(byCmd)
      }
      if (deviceUpdates.isEmpty()) {
        inferDeviceEffectFromText(irName)?.let { (dev, eff) ->
          deviceUpdates[dev] = eff
        }
      }
    }

    // 3. Command execution log: "MQTT run: TV ON" / "Executed: ..."
    val execMatch = rxExecLine.find(msg)
    if (execMatch != null) {
      val target = execMatch.groupValues[1].trim().trim('"', '\'')
      val matchedCmd =
        commands.firstOrNull { cmd ->
          cmd.name.equals(target, ignoreCase = true) ||
            cmd.phrases.any { it.equals(target, ignoreCase = true) }
        }
      if (matchedCmd != null) {
        val effects = inferCommandEffects(matchedCmd, resolvedSlots, relayMapping)
        relayUpdates.putAll(effects.relayUpdates)
        deviceUpdates.putAll(effects.deviceUpdates)
      } else {
        inferDeviceEffectFromText(target)?.let { (dev, eff) ->
          deviceUpdates[dev] = eff
        }
      }
    }

    // 4. Transcribed / Say phrase logs (only if they match a known phrase or explicit ON/OFF text)
    if (irMatch == null && execMatch == null) {
      val trMatch = rxTranscribedLine.find(msg)
      if (trMatch != null) {
        val phrase = trMatch.groupValues[1].trim()
        val matchedCmd =
          commands.firstOrNull { cmd ->
            cmd.name.equals(phrase, ignoreCase = true) ||
              cmd.phrases.any { p -> phrase.contains(p, ignoreCase = true) }
          }
        if (matchedCmd != null) {
          val effects = inferCommandEffects(matchedCmd, resolvedSlots, relayMapping)
          relayUpdates.putAll(effects.relayUpdates)
          deviceUpdates.putAll(effects.deviceUpdates)
        } else {
          // Only accept explicit ON/OFF (not ambiguous toggles) from raw transcriptions
          inferDeviceEffectFromText(phrase)?.let { (dev, eff) ->
            if (eff is StateActionEffect.Explicit) {
              deviceUpdates[dev] = eff
            }
          }
        }
      }
    }

    return LogInferenceResult(relayUpdates = relayUpdates, deviceUpdates = deviceUpdates)
  }

  /**
   * Computes what relays and device states are affected when executing [cmd].
   */
  fun inferCommandEffects(
    cmd: VoiceCommand,
    resolvedSlots: Map<ControlSlot, Int>,
    relayMapping: Map<ControlDeviceKey, Int>,
  ): LogInferenceResult {
    val relayUpdates = mutableMapOf<Int, Boolean>()
    val deviceUpdates = mutableMapOf<ControlDeviceKey, StateActionEffect>()

    // Step-level relay effects
    for (step in cmd.steps) {
      if (StepType.fromApi(step.type) == StepType.RELAY) {
        val parsed = parseRelayActionFromStep(step.`val`)
        if (parsed != null && parsed.second is StateActionEffect.Explicit) {
          relayUpdates[parsed.first] = (parsed.second as StateActionEffect.Explicit).isOn
        }
      }
    }

    // Slot-based matching (strongest signal for ON vs OFF vs Toggle)
    for (dev in ControlDeviceKey.entries) {
      val boundOn = resolvedSlots[dev.onSlot]
      val boundOff = resolvedSlots[dev.offSlot]
      when (cmd.id) {
        boundOff -> deviceUpdates[dev] = StateActionEffect.Explicit(false)
        boundOn -> {
          if (boundOff != null) {
            deviceUpdates[dev] = StateActionEffect.Explicit(true)
          } else {
            val textEffect = classifyActionFromName("${cmd.name} ${cmd.phrases.joinToString(" ")}")
            deviceUpdates[dev] = textEffect
          }
        }
      }
    }

    // Fallback: keyword matching on command name/category/phrases if not explicitly slotted
    if (deviceUpdates.isEmpty()) {
      inferDeviceEffectFromText("${cmd.name} ${cmd.cat} ${cmd.phrases.joinToString(" ")}")
        ?.let { (dev, eff) -> deviceUpdates[dev] = eff }
    }

    // Sync explicit device update to mapped relay if step didn't explicitly state on/off
    deviceUpdates.forEach { (dev, eff) ->
      val relayNum = relayMapping[dev]
      if (relayNum != null && !relayUpdates.containsKey(relayNum) && eff is StateActionEffect.Explicit) {
        relayUpdates[relayNum] = eff.isOn
      }
    }

    return LogInferenceResult(relayUpdates = relayUpdates, deviceUpdates = deviceUpdates)
  }

  private fun inferFromCommandsUsingIr(
    irId: Int,
    commands: List<VoiceCommand>,
    resolvedSlots: Map<ControlSlot, Int>,
  ): Map<ControlDeviceKey, StateActionEffect> {
    val matches =
      commands.filter { cmd ->
        cmd.steps.any {
          StepType.fromApi(it.type) == StepType.IR && it.`val`.trim() == irId.toString()
        }
      }
    if (matches.isEmpty()) return emptyMap()
    val out = mutableMapOf<ControlDeviceKey, StateActionEffect>()
    for (dev in ControlDeviceKey.entries) {
      val onId = resolvedSlots[dev.onSlot]
      val offId = resolvedSlots[dev.offSlot]
      when {
        matches.any { it.id == offId } && matches.none { it.id == onId } ->
          out[dev] = StateActionEffect.Explicit(false)
        matches.any { it.id == onId } && matches.none { it.id == offId } ->
          out[dev] =
            if (offId != null) StateActionEffect.Explicit(true)
            else classifyActionFromName(matches.first { it.id == onId }.name)
        matches.size == 1 -> {
          val sole = matches.first()
          inferDeviceEffectFromText(sole.name)?.let { (d, e) -> out[d] = e }
        }
      }
    }
    return out
  }

  fun inferDeviceEffectFromText(text: String): Pair<ControlDeviceKey, StateActionEffect>? {
    val dev =
      when {
        rxTv.containsMatchIn(text) -> ControlDeviceKey.TV
        rxAc.containsMatchIn(text) -> ControlDeviceKey.AC
        rxCeil.containsMatchIn(text) -> ControlDeviceKey.CEIL
        rxRing.containsMatchIn(text) -> ControlDeviceKey.RING
        else -> return null
      }
    return dev to classifyActionFromName(text)
  }

  fun classifyActionFromName(text: String): StateActionEffect {
    val hasToggle = rxToggleWord.containsMatchIn(text)
    if (hasToggle) return StateActionEffect.Toggle
    val hasOff = rxOffWord.containsMatchIn(text)
    val hasOn = rxOnWord.containsMatchIn(text)
    return when {
      hasOff && !hasOn -> StateActionEffect.Explicit(false)
      hasOn && !hasOff -> StateActionEffect.Explicit(true)
      else -> StateActionEffect.Toggle
    }
  }
}
