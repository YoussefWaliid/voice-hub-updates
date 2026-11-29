package com.example

import com.example.data.model.AutoTimerRule
import com.example.data.model.AutomationAction
import com.example.data.model.CurrentProtectionConfig
import com.example.data.model.DailyEnergyRecord
import com.example.data.model.PowerAutomationRule
import com.example.data.model.PowerCondition
import com.example.data.model.RoomIconKey
import com.example.data.model.SmartTimerOutletConfig
import com.example.data.model.StripConnectionMode
import com.example.data.model.StripFeatureConfig
import com.example.data.model.StripLayoutMode
import com.example.data.model.StripOutlet
import com.example.data.model.StripRoom
import com.example.data.model.StripSchedule
import com.example.data.model.StripStatus
import com.example.data.model.VoltageProtectionConfig
import com.example.data.remote.MttlProtocolParser
import com.example.ui.viewmodel.StripAutomationEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StripProtocolAndAutomationTest {

  @Test
  fun mttlProtocolParser_parsesBootInfoVoltEchoAndTelemetry() {
    val boot = MttlProtocolParser.parseBootInfo("up:bootinfo:MTTL-W01;aabbccddeeff;AABBCCDDEEFF;1.2.0;connect")
    assertNotNull(boot)
    assertEquals("MTTL-W01", boot!!.model)
    assertEquals("AABBCCDDEEFF", boot.mac)
    assertEquals("1.2.0", boot.fw)
    assertNull(MttlProtocolParser.parseBootInfo("up:bootinfo:MTTL-W01;aabb;aabb;1.0;connect"))

    val flexBoot = MttlProtocolParser.parseFlexibleBootInfo("up:bootinfo:MTTL-W01;AABBCCDDEEFF;112233445566;1.2.1;reconnect")
    assertNotNull(flexBoot)
    assertEquals("MTTL-W01", flexBoot!!.model)
    assertEquals("AABBCCDDEEFF", flexBoot.mac)
    assertEquals("1.2.1", flexBoot.fw)

    val mqttWithTemp =
      com.example.data.remote.MqttClientManager.parseMqttStrip(
        """{"c":1,"v":221.5,"o":[1,0,1,0],"w":[50.2,0.0,12.4,0.0],"t":[34,28,31,27]}""",
      )
    assertNotNull(mqttWithTemp)
    assertEquals(34, mqttWithTemp!!.o[0].t)
    assertEquals(31, mqttWithTemp.o[2].t)

    assertEquals(223.4f, MttlProtocolParser.parseVoltLine("up:power_report:1:vol:223400")!!, 0.05f)
    assertEquals(220.0f, MttlProtocolParser.parseVoltLine("up:event:power_report:1:vol:220")!!, 0.05f)
    assertNull(MttlProtocolParser.parseVoltLine("up:power_report:1:vol:999"))

    assertEquals(2 to true, MttlProtocolParser.parseOnoffEcho("up:onoff:2:on"))
    assertEquals(4 to false, MttlProtocolParser.parseOnoffEcho("up:event:onoff:4:off"))
    assertEquals("up:onoff:0:off", MttlProtocolParser.formatOnoffCommand(0, false))

    // Construct a valid up:getinfo body (no prefix): 4 channels * 12 semicolon fields
    fun chRec(state: String, mw: Long, whHex: String, evHex: String, temp: Int): String =
      "0;$state;0;on;on;$mw;$whHex;0;0;0;$evHex;$temp"
    val body =
      "1:${chRec("on", 55400, "00000100", "00", 31)}:" +
        "2:${chRec("off", 0, "00000010", "00", 29)}:" +
        "3:${chRec("on", 12000, "00000020", "00", 30)}:" +
        "4:${chRec("on", 1000, "00000005", "01", 42)}"
    val frame = MttlProtocolParser.parseGetInfoBody(body)
    assertNotNull(frame)
    assertEquals(4, frame!!.outlets.size)
    assertTrue(frame.outlets[0].isOn)
    assertEquals(55.4f, frame.outlets[0].w, 0.05f)
    assertEquals(256L, frame.outlets[0].wh)
    assertEquals(31, frame.outlets[0].t)
    assertTrue(frame.outlets[0].isHealthy)
    assertFalse(frame.outlets[1].isOn)
    assertFalse(frame.outlets[3].isHealthy) // ev=01 fault
  }

  @Test
  fun automationEngine_voltageAndCurrentProtectionTripAfterHold() {
    val engine = StripAutomationEngine()
    val cfg =
      StripFeatureConfig(
        voltageProtection = VoltageProtectionConfig(enabled = true, minVolts = 180f, maxVolts = 250f),
        currentProtection = CurrentProtectionConfig(enabled = true, maxAmps = 10f),
      )
    val overVoltStrip =
      StripStatus(
        on = true,
        v = 262f,
        o = listOf(
          StripOutlet(on = 1, w = 100f),
          StripOutlet(on = 1, w = 2860f), // ~10.9A at 262V (> 10A)
          StripOutlet(on = 0, w = 0f),
          StripOutlet(on = 0, w = 0f),
        ),
      )

    // Initial sample starts timers, doesn't trip immediately
    val r1 = engine.evaluateTelemetry(overVoltStrip, cfg, emptyMap(), nowMs = 1_000L)
    assertTrue(r1.commands.isEmpty())

    // After 1.6s both voltage (all=0) and current overload (outlet 2) trip
    val r2 = engine.evaluateTelemetry(overVoltStrip, cfg, emptyMap(), nowMs = 2_600L)
    assertEquals(2, r2.commands.size)
    assertTrue(r2.commands.any { it.outletNumber == 0 && !it.turnOn && it.isWarning })
    assertTrue(r2.commands.any { it.outletNumber == 2 && !it.turnOn && it.isWarning })
  }

  @Test
  fun automationEngine_autoTimerAndPowerRuleFireAtExpectedTimes() {
    val engine = StripAutomationEngine()
    val cfg =
      StripFeatureConfig(
        autoTimers = listOf(AutoTimerRule(outletIndex = 0, enabled = true, afterMinutes = 1)),
        powerAutomations =
          listOf(
            PowerAutomationRule(
              id = "r1",
              outletIndex = 2,
              condition = PowerCondition.DROPS_BELOW,
              thresholdWatts = 10f,
              heldMinutes = 1,
              action = AutomationAction.SWITCH_OFF,
              enabled = true,
            ),
          ),
      )
    val strip =
      StripStatus(
        on = true,
        v = 220f,
        o = listOf(
          StripOutlet(on = 1, w = 40f),
          StripOutlet(on = 0, w = 0f),
          StripOutlet(on = 1, w = 3.2f),
          StripOutlet(on = 0, w = 0f),
        ),
      )

    engine.evaluateTelemetry(strip, cfg, emptyMap(), nowMs = 10_000L)
    assertEquals(45, engine.remainingAutoTimerSeconds(0, cfg, nowMs = 25_000L))

    val res = engine.evaluateTelemetry(strip, cfg, emptyMap(), nowMs = 71_000L)
    assertTrue(res.commands.any { it.outletNumber == 1 && !it.turnOn })
    assertTrue(res.commands.any { it.outletNumber == 3 && !it.turnOn })
  }

  @Test
  fun automationEngine_clockScheduleAndSmartTimerTrigger() {
    val engine = StripAutomationEngine()
    val cal = Calendar.getInstance().apply {
      set(Calendar.YEAR, 2026)
      set(Calendar.DAY_OF_YEAR, 120)
      set(Calendar.HOUR_OF_DAY, 21)
      set(Calendar.MINUTE, 30)
    }
    val dow = cal.get(Calendar.DAY_OF_WEEK)
    val cfg =
      StripFeatureConfig(
        schedules =
          listOf(
            StripSchedule(
              id = "s1",
              outletIndex = 1,
              turnOn = true,
              hour = 21,
              minute = 30,
              repeatWeekly = false,
              daysOfWeek = listOf(dow),
              enabled = true,
            ),
          ),
        smartTimers =
          listOf(
            SmartTimerOutletConfig(outletIndex = 0, enabled = true, activeHours = listOf(21)),
          ),
      )
    val strip =
      StripStatus(
        on = true,
        v = 220f,
        o = List(4) { StripOutlet(on = 0, w = 0f) },
      )

    val eval = engine.evaluateClock(strip, cfg, emptyMap(), calendar = cal)
    assertEquals(2, eval.commands.size)
    val schedCmd = eval.commands.first { it.markScheduleId == "s1" }
    assertEquals(2, schedCmd.outletNumber)
    assertTrue(schedCmd.turnOn)
    assertEquals("s1", schedCmd.disableOneTimeScheduleId)

    val smartCmd = eval.commands.first { it.outletNumber == 1 }
    assertTrue(smartCmd.turnOn)
  }

  @Test
  fun stripFeatureConfig_roundTripsMoshiJson() {
    val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter(StripFeatureConfig::class.java)
    val orig =
      StripFeatureConfig(
        connectionMode = StripConnectionMode.DIRECT_LAN,
        layoutMode = StripLayoutMode.SOCKET_BAR,
        stripName = "Desk Strip",
        doubleTapGuard = true,
        lockedTargets = listOf(-1, 2),
        tariffEgpPerKwh = 1.65,
        rooms = listOf(StripRoom("r1", "Studio", RoomIconKey.BOLT, listOf(0, 1))),
        dailyEnergyHistory = listOf(DailyEnergyRecord("2026-11-23", listOf(0.5, 0.25, 0.0, 0.1))),
      )
    val decoded = adapter.fromJson(adapter.toJson(orig))
    assertEquals(orig, decoded)
  }
}
