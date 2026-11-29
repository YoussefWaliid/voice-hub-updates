package com.example

import com.example.data.model.CommandStep
import com.example.data.model.ControlDeviceKey
import com.example.data.model.ControlSlot
import com.example.data.model.ControlSlotResolver
import com.example.data.model.DeviceStateInference
import com.example.data.model.IrSignal
import com.example.data.model.RelayMappingMode
import com.example.data.model.StateActionEffect
import com.example.data.model.StripOutlet
import com.example.data.model.StripStatus
import com.example.data.model.VoiceCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceStateInferenceTest {

  @Test
  fun resolveRelayMapping_detectsFromStepsCachedAndOverrides() {
    val commands =
      listOf(
        VoiceCommand(
          id = 1,
          name = "نور السقف",
          cat = "Lighting",
          steps = listOf(CommandStep("relay", "2:toggle")),
        ),
        VoiceCommand(
          id = 2,
          name = "Ring Light ON",
          cat = "Lighting",
          steps = listOf(CommandStep("relay", "1:on")),
        ),
      )
    val resolved = ControlSlotResolver.resolve(commands, emptyMap())

    val autoDetected =
      DeviceStateInference.resolveRelayMapping(
        mode = RelayMappingMode.AUTO,
        commands = commands,
        resolvedSlots = resolved,
        cachedRelays = emptyMap(),
      )
    assertEquals(2, autoDetected[ControlDeviceKey.CEIL])
    assertEquals(1, autoDetected[ControlDeviceKey.RING])

    // Override beats auto-detection
    val overridden =
      DeviceStateInference.resolveRelayMapping(
        mode = RelayMappingMode.CEIL_1_RING_2,
        commands = commands,
        resolvedSlots = resolved,
        cachedRelays = emptyMap(),
      )
    assertEquals(1, overridden[ControlDeviceKey.CEIL])
    assertEquals(2, overridden[ControlDeviceKey.RING])

    // Remote mode without steps falls back to cached relays
    val cachedFallback =
      DeviceStateInference.resolveRelayMapping(
        mode = RelayMappingMode.AUTO,
        commands = emptyList(),
        resolvedSlots = emptyMap(),
        cachedRelays = mapOf(ControlDeviceKey.CEIL.key to 2, ControlDeviceKey.RING.key to 1),
      )
    assertEquals(2, cachedFallback[ControlDeviceKey.CEIL])
    assertEquals(1, cachedFallback[ControlDeviceKey.RING])
  }

  @Test
  fun parseLogLine_extractsRelayIrCommandAndIgnoresErrors() {
    val commands =
      listOf(
        VoiceCommand(
          id = 10,
          name = "التلفزيون",
          cat = "Media",
          steps = listOf(CommandStep("ir", "5")),
        ),
        VoiceCommand(
          id = 11,
          name = "تشغيل التكييف",
          cat = "Climate",
          steps = listOf(CommandStep("ir", "6")),
        ),
        VoiceCommand(
          id = 12,
          name = "اطفاء التكييف",
          cat = "Climate",
          steps = listOf(CommandStep("ir", "7")),
        ),
      )
    val resolved = ControlSlotResolver.resolve(commands, emptyMap())
    val irSignals =
      listOf(
        IrSignal(id = 5, name = "LG Power"),
        IrSignal(id = 6, name = "AC Cool"),
        IrSignal(id = 7, name = "AC Power Off"),
      )
    val relayMap = mapOf(ControlDeviceKey.CEIL to 1, ControlDeviceKey.RING to 2)

    val relayOn =
      DeviceStateInference.parseLogLine(
        line = "[10:15:02 AM] Relay 1 -> ON",
        commands = commands,
        resolvedSlots = resolved,
        irSignals = irSignals,
        relayMapping = relayMap,
      )
    assertEquals(true, relayOn.relayUpdates[1])

    val relayOff =
      DeviceStateInference.parseLogLine(
        line = "relay/2: 0",
        commands = commands,
        resolvedSlots = resolved,
        irSignals = irSignals,
        relayMapping = relayMap,
      )
    assertEquals(false, relayOff.relayUpdates[2])

    val tvIr =
      DeviceStateInference.parseLogLine(
        line = "Sent IR: LG Power (67 pulses)",
        commands = commands,
        resolvedSlots = resolved,
        irSignals = irSignals,
        relayMapping = relayMap,
      )
    assertEquals(StateActionEffect.Toggle, tvIr.deviceUpdates[ControlDeviceKey.TV])

    val acOff =
      DeviceStateInference.parseLogLine(
        line = "MQTT run: اطفاء التكييف",
        commands = commands,
        resolvedSlots = resolved,
        irSignals = irSignals,
        relayMapping = relayMap,
      )
    assertEquals(StateActionEffect.Explicit(false), acOff.deviceUpdates[ControlDeviceKey.AC])

    val acOn =
      DeviceStateInference.parseLogLine(
        line = "Executed: تشغيل التكييف",
        commands = commands,
        resolvedSlots = resolved,
        irSignals = irSignals,
        relayMapping = relayMap,
      )
    assertEquals(StateActionEffect.Explicit(true), acOn.deviceUpdates[ControlDeviceKey.AC])

    val errorLine =
      DeviceStateInference.parseLogLine(
        line = "Error: IR signal TV Power not found",
        commands = commands,
        resolvedSlots = resolved,
        irSignals = irSignals,
        relayMapping = relayMap,
      )
    assertTrue(errorLine.relayUpdates.isEmpty())
    assertTrue(errorLine.deviceUpdates.isEmpty())

    val killAll =
      DeviceStateInference.parseLogLine(
        line = "Executed: Everything OFF",
        commands = commands,
        resolvedSlots = resolved,
        irSignals = irSignals,
        relayMapping = relayMap,
      )
    assertTrue(killAll.resetAllToOff)
    assertEquals(false, killAll.relayUpdates[1])
    assertEquals(false, killAll.relayUpdates[2])
    assertEquals(StateActionEffect.Explicit(false), killAll.deviceUpdates[ControlDeviceKey.TV])
    assertEquals(StateActionEffect.Explicit(false), killAll.deviceUpdates[ControlDeviceKey.AC])
  }

  @Test
  fun inferStripDeviceStates_tracksActiveWattsStandbyAndOutletPower() {
    val commands =
      listOf(
        VoiceCommand(
          id = 20,
          name = "AC Power",
          cat = "Climate",
          steps = listOf(CommandStep("strip", "3:on")),
        ),
      )
    val resolved = ControlSlotResolver.resolve(commands, emptyMap())
    val outletNames = mapOf(0 to "التليفزيون")

    // TV drawing 55W, AC outlet #3 drawing 920W -> both ON
    val activeStrip =
      StripStatus(
        on = true,
        v = 221f,
        o =
          listOf(
            StripOutlet(on = 1, w = 55.0f),
            StripOutlet(on = 0, w = 0f),
            StripOutlet(on = 1, w = 920.0f),
            StripOutlet(on = 0, w = 0f),
          ),
      )
    val activeRes =
      DeviceStateInference.inferStripDeviceStates(
        commands = commands,
        resolvedSlots = resolved,
        outletNames = outletNames,
        stripStatus = activeStrip,
        peakOutletWatts = mapOf(0 to 55.0f, 2 to 920.0f),
      )
    assertEquals(true, activeRes[ControlDeviceKey.TV]?.isOn)
    assertEquals(true, activeRes[ControlDeviceKey.AC]?.isOn)

    // TV drops to 0.9W standby after having peaked at 55W -> inferred OFF; AC outlet turned OFF -> OFF
    val standbyStrip =
      StripStatus(
        on = true,
        v = 221f,
        o =
          listOf(
            StripOutlet(on = 1, w = 0.9f),
            StripOutlet(on = 0, w = 0f),
            StripOutlet(on = 0, w = 0f),
            StripOutlet(on = 0, w = 0f),
          ),
      )
    val standbyRes =
      DeviceStateInference.inferStripDeviceStates(
        commands = commands,
        resolvedSlots = resolved,
        outletNames = outletNames,
        stripStatus = standbyStrip,
        peakOutletWatts = mapOf(0 to 55.0f, 2 to 920.0f),
      )
    assertFalse(standbyRes[ControlDeviceKey.TV]!!.isOn!!)
    assertFalse(standbyRes[ControlDeviceKey.AC]!!.isOn!!)

    // When strip is offline, returns empty map
    val offlineRes =
      DeviceStateInference.inferStripDeviceStates(
        commands = commands,
        resolvedSlots = resolved,
        outletNames = outletNames,
        stripStatus = standbyStrip.copy(on = false),
        peakOutletWatts = mapOf(0 to 55.0f),
      )
    assertNull(offlineRes[ControlDeviceKey.TV])
  }
}
