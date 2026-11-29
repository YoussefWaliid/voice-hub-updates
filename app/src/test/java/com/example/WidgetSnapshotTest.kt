package com.example

import com.example.data.model.ControlDeviceKey
import com.example.data.model.DeviceStateSource
import com.example.data.model.StripOutlet
import com.example.data.model.StripStatus
import com.example.data.model.VoiceCommand
import com.example.ui.theme.ArabicStrings
import com.example.ui.theme.EnglishStrings
import com.example.widget.EverythingOffWidgetAction
import com.example.widget.RefreshWidgetAction
import com.example.widget.StripAllWidgetAction
import com.example.widget.ToggleClapWidgetAction
import com.example.widget.ToggleDeviceWidgetAction
import com.example.widget.ToggleOutletWidgetAction
import com.example.widget.WidgetActionService
import com.example.widget.WidgetDeviceSnapshot
import com.example.widget.WidgetSnapshot
import com.example.widget.buildWidgetStatusText
import com.example.widget.buildWidgetSubtitleText
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSnapshotTest {

  @Test
  fun widgetSnapshot_roundTripsJsonAndConvertsDeviceStates() {
    val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter(WidgetSnapshot::class.java)

    val original =
      WidgetSnapshot(
        hubOnline = true,
        commands = listOf(VoiceCommand(id = 1, name = "Ceiling Light", cat = "Lighting")),
        stripStatus =
          StripStatus(
            on = true,
            v = 221.5f,
            o = listOf(StripOutlet(on = 1, w = 42.3f), StripOutlet(on = 0, w = 0f), StripOutlet(), StripOutlet()),
          ),
        relay1On = true,
        relay2On = false,
        clapOn = true,
        devices =
          listOf(
            WidgetDeviceSnapshot(
              key = ControlDeviceKey.CEIL.key,
              isOn = true,
              source = DeviceStateSource.RELAY.name,
              relayNumber = 1,
            ),
            WidgetDeviceSnapshot(
              key = ControlDeviceKey.TV.key,
              isOn = true,
              source = DeviceStateSource.STRIP.name,
              watts = 42.3f,
            ),
          ),
        peakOutletWatts = mapOf("0" to 45.0f),
        lastLogCursor = 1024L,
        isBusy = false,
        lastError = "",
        lastUpdatedMs = 123456L,
      )

    val json = adapter.toJson(original)
    val decoded = adapter.fromJson(json)
    assertNotNull(decoded)
    assertEquals(original, decoded)
    assertEquals(1024L, decoded!!.lastLogCursor)

    val ceilLive = decoded.deviceStateFor(ControlDeviceKey.CEIL)
    assertEquals(true, ceilLive?.isOn)
    assertEquals(DeviceStateSource.RELAY, ceilLive?.source)
    assertEquals(1, ceilLive?.relayNumber)

    val tvLive = decoded.deviceStateFor(ControlDeviceKey.TV)
    assertEquals(true, tvLive?.isOn)
    assertEquals(DeviceStateSource.STRIP, tvLive?.source)
    assertEquals(42.3f, tvLive?.watts ?: 0f, 0.01f)
  }

  @Test
  fun widgetActionCallbacks_havePublicZeroArgConstructors() {
    val callbackClasses =
      listOf(
        RefreshWidgetAction::class.java,
        ToggleOutletWidgetAction::class.java,
        StripAllWidgetAction::class.java,
        ToggleDeviceWidgetAction::class.java,
        ToggleClapWidgetAction::class.java,
        EverythingOffWidgetAction::class.java,
      )
    callbackClasses.forEach { clazz ->
      val instance = clazz.getDeclaredConstructor().newInstance()
      assertTrue(instance is androidx.glance.appwidget.action.ActionCallback)
    }
  }

  @Test
  fun arabicWidgetTexts_isolateLtrNumericUnitsForBidi() {
    val status =
      buildWidgetStatusText(
        isAr = true,
        isConfigured = true,
        isRemote = false,
        stripLive = true,
        hubOnline = true,
        totalWatts = 78.7,
        s = ArabicStrings,
      )
    assertEquals("محلي · \u206678.7W\u2069", status)

    val subtitle =
      buildWidgetSubtitleText(
        isAr = true,
        isConfigured = true,
        stripLive = true,
        activeCount = 2,
        voltage = 204f,
      )
    assertEquals("\u20662/4\u2069 مخارج شغّالة · \u2066204V\u2069", subtitle)

    val enStatus =
      buildWidgetStatusText(
        isAr = false,
        isConfigured = true,
        isRemote = true,
        stripLive = true,
        hubOnline = true,
        totalWatts = 140.0,
        s = EnglishStrings,
      )
    assertEquals("Remote · 140W", enStatus)
  }

  @Test
  fun widgetServiceIntentActions_constantsAreDistinct() {
    val actions =
      setOf(
        WidgetActionService.ACTION_REFRESH,
        WidgetActionService.ACTION_REFRESH_CONTROL,
        WidgetActionService.ACTION_TOGGLE_OUTLET,
        WidgetActionService.ACTION_STRIP_ALL,
        WidgetActionService.ACTION_TOGGLE_DEVICE,
        WidgetActionService.ACTION_TOGGLE_CLAP,
        WidgetActionService.ACTION_EVERYTHING_OFF,
      )
    assertEquals(7, actions.size)
    assertFalse(actions.any { it.isBlank() })
  }
}
