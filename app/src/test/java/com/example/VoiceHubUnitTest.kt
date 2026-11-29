package com.example

import com.example.data.local.PreferencesRepository
import com.example.data.local.UserPreferences
import com.example.data.model.AppSettingsBackup
import com.example.data.model.BackupIrSignal
import com.example.data.model.BackupPayload
import com.example.data.model.ClapStatus
import com.example.data.model.CommandStep
import com.example.data.model.ConnectionMode
import com.example.data.model.ControlSlot
import com.example.data.model.ControlSlotResolver
import com.example.data.model.DailyEnergyRecord
import com.example.data.model.DeviceInfo
import com.example.data.model.FullAppBackupPayload
import com.example.data.model.RelayStatus
import com.example.data.model.StepType
import com.example.data.model.StripFeatureConfig
import com.example.data.model.StripRoom
import com.example.data.model.VoiceCommand
import com.example.data.remote.AppUpdateChecker
import com.example.data.remote.EspDiscoveryManager
import com.example.data.remote.MqttClientManager
import com.example.shortcuts.AppShortcutSyncManager
import com.example.ui.theme.ArabicStrings
import com.example.ui.theme.EnglishStrings
import com.example.ui.viewmodel.EnergyCostCalculator
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceHubUnitTest {

  @Test
  fun defaultPreferences_usesLocalConnectionModeAndMqttDefaults() {
    val prefs = UserPreferences()
    assertEquals(ConnectionMode.LOCAL, prefs.connectionMode)
    assertEquals("bc11c1a6.ala.eu-central-1.emqxsl.com", prefs.mqttHost)
    assertEquals(8883, prefs.mqttPort)
    assertEquals("youssef-va-4827", prefs.mqttPrefix)
    assertEquals("YoussefWaliid/voice-hub-updates", prefs.updateCheckUrl)
  }

  @Test
  fun normalizeHostInput_addsHttpAndTrimsSlash() {
    assertEquals("http://192.168.1.50", PreferencesRepository.normalizeHostInput(" 192.168.1.50/ "))
    assertEquals("http://voicehub.local", PreferencesRepository.normalizeHostInput("http://voicehub.local/"))
    assertEquals("", PreferencesRepository.normalizeHostInput("   "))
    assertEquals("bc11c1a6.ala.eu-central-1.emqxsl.com", PreferencesRepository.normalizeMqttHost("ssl://bc11c1a6.ala.eu-central-1.emqxsl.com/"))
    assertEquals("youssef-va-4827", PreferencesRepository.normalizeMqttPrefix(" /youssef-va-4827/ "))
  }

  @Test
  fun mqttParsers_decodeStripAndCommands() {
    val strip = MqttClientManager.parseMqttStrip("""{"c":1,"o":[0,1,0,1],"w":[0.0,50.2,0.0,18.5],"v":222.0}""")
    assertNotNull(strip)
    assertTrue(strip!!.on)
    assertEquals(222.0f, strip.v, 0.01f)
    assertFalse(strip.o[0].isOn)
    assertTrue(strip.o[1].isOn)
    assertEquals(50.2f, strip.o[1].w, 0.01f)
    assertTrue(strip.o[3].isOn)

    val cmds = MqttClientManager.parseMqttCommands("""[{"id":3,"name":"Ring Light ON","cat":"Lighting"},{"id":4,"name":"PC ON","cat":"PC"}]""")
    assertEquals(2, cmds.size)
    assertEquals(3, cmds[0].id)
    assertEquals("Ring Light ON", cmds[0].name)

    val resolved = ControlSlotResolver.resolve(cmds, emptyMap())
    assertEquals(3, resolved[ControlSlot.RING_ON])
    assertEquals(4, resolved[ControlSlot.PC_ON])
  }

  @Test
  fun controlSlotResolver_autoMatchesEnglishAndArabicCommands() {
    val commands =
      listOf(
        VoiceCommand(id = 1, name = "نور السقف", cat = "Lighting"),
        VoiceCommand(id = 2, name = "Ring Light ON", cat = "Lighting"),
        VoiceCommand(id = 3, name = "Ring Light OFF", cat = "Lighting"),
        VoiceCommand(id = 4, name = "PC ON", cat = "Computer"),
        VoiceCommand(id = 5, name = "PC Shutdown", cat = "Computer"),
        VoiceCommand(id = 6, name = "PC Sleep", cat = "Computer"),
        VoiceCommand(id = 7, name = "التلفزيون", cat = "Media"),
        VoiceCommand(id = 8, name = "اطفاء التكييف", cat = "Climate"),
        VoiceCommand(id = 9, name = "تشغيل التكييف", cat = "Climate"),
      )

    val resolved = ControlSlotResolver.resolve(commands, emptyMap())

    assertEquals(1, resolved[ControlSlot.CEIL_ON])
    assertNull(resolved[ControlSlot.CEIL_OFF])
    assertEquals(2, resolved[ControlSlot.RING_ON])
    assertEquals(3, resolved[ControlSlot.RING_OFF])
    assertEquals(4, resolved[ControlSlot.PC_ON])
    assertEquals(5, resolved[ControlSlot.PC_OFF])
    assertEquals(6, resolved[ControlSlot.PC_SLEEP])
    assertEquals(7, resolved[ControlSlot.TV_ON])
    assertEquals(8, resolved[ControlSlot.AC_OFF])
    assertEquals(9, resolved[ControlSlot.AC_ON])
  }

  @Test
  fun controlSlotResolver_respectsManualPinAndUnpinSentinel() {
    val commands =
      listOf(
        VoiceCommand(id = 10, name = "Ceiling Light", cat = "Lighting"),
        VoiceCommand(id = 20, name = "Custom Lamp", cat = "Lighting"),
      )

    val resolved =
      ControlSlotResolver.resolve(
        commands,
        mapOf(
          ControlSlot.CEIL_ON to 20,
          ControlSlot.TV_ON to -1,
        ),
      )

    assertEquals(20, resolved[ControlSlot.CEIL_ON])
    assertNull(resolved[ControlSlot.TV_ON])
  }

  @Test
  fun backupPayload_roundTripsMoshiJson() {
    val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter(BackupPayload::class.java)

    val original =
      BackupPayload(
        app = "voice-hub",
        version = 2,
        exported = "2026-11-14T12:00:00Z",
        commands =
          listOf(
            VoiceCommand(
              id = 1,
              name = "Desk Lamp",
              cat = "Lighting",
              phrases = listOf("turn on desk lamp"),
              steps = listOf(CommandStep("strip", "2:on"), CommandStep("clap", "toggle")),
            ),
          ),
        ir = listOf(BackupIrSignal(id = 1, name = "TV Power", khz = 38, rep = 1, pulses = listOf(9000, 4500, 560, 560, 560))),
      )

    val json = adapter.toJson(original)
    val decoded = adapter.fromJson(json)
    assertEquals(original, decoded)
  }

  @Test
  fun fullAppBackupPayload_roundTripsMoshiJson() {
    val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    val adapter = moshi.adapter(FullAppBackupPayload::class.java)

    val original =
      FullAppBackupPayload(
        app = "voice-hub-app-settings",
        version = 1,
        exported = "2026-11-29T12:00:00Z",
        settings =
          AppSettingsBackup(
            espHost = "http://192.168.1.15",
            mqttHost = "bc11c1a6.ala.eu-central-1.emqxsl.com",
            mqttPort = 8883,
            outletNames = mapOf("0" to "PC", "1" to "Monitor"),
            pinnedSlots = mapOf("ceil" to 3),
            autoSwitchMode = true,
            alertOnHubDisconnect = false,
            energyCurrency = "SAR",
          ),
        stripConfig =
          StripFeatureConfig(
            stripName = "Desk Strip",
            rooms = listOf(StripRoom(id = "r1", name = "Studio", outletIndices = listOf(0, 1))),
          ),
      )

    val json = adapter.toJson(original)
    val decoded = adapter.fromJson(json)
    assertEquals(original, decoded)
  }

  @Test
  fun v63Models_decodeClapRelayAndDeviceInfo() {
    val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

    val clapAdapter = moshi.adapter(ClapStatus::class.java)
    val noClap = clapAdapter.fromJson("""{"on":1,"p":1500,"m2":1,"m3":2,"pk":0,"hf":0.00,"at":-1}""")
    assertNotNull(noClap)
    assertTrue(noClap!!.isEnabled)
    assertEquals(1500f, noClap.p, 0.01f)
    assertEquals(32768f, noClap.x, 0.01f)
    assertEquals(1, noClap.m2)
    assertEquals(2, noClap.m3)
    assertEquals(-1L, noClap.at)

    val withClap = clapAdapter.fromJson("""{"on":0,"p":2200,"x":18500,"m2":2,"m3":0,"pk":3450,"hf":1.24,"at":14}""")
    assertNotNull(withClap)
    assertFalse(withClap!!.isEnabled)
    assertEquals(18500f, withClap.x, 0.01f)
    assertEquals(3450f, withClap.pk, 0.01f)
    assertEquals(1.24f, withClap.hf, 0.01f)
    assertEquals(14L, withClap.at)

    assertEquals(StepType.CLAP, StepType.fromApi("clap"))

    val relayAdapter = moshi.adapter(RelayStatus::class.java)
    val relays = relayAdapter.fromJson("""{"r1":1,"r2":0}""")
    assertNotNull(relays)
    assertEquals(1, relays!!.r1)
    assertEquals(0, relays.r2)

    val infoAdapter = moshi.adapter(DeviceInfo::class.java)
    val info = infoAdapter.fromJson(
      """{"ip":"192.168.1.50","rssi":-55,"heap":142000,"maxblk":98000,"psram":7200000,"up":3660,"wake":"computer","sync":1,"now":"2026-11-25 14:00:00","vs":"record","vsage":1200,"wshort":3,"wlim":1,"whit":19}""",
    )
    assertNotNull(info)
    assertEquals(98000L, info!!.maxblk)
    assertEquals("record", info.vs)
    assertEquals(1200L, info.vsage)
    assertEquals(3L, info.wshort)
    assertEquals(1L, info.wlim)
    assertEquals(19L, info.whit)
  }

  @Test
  fun appUpdateChecker_normalizesEndpointsAndValidatesUrls() {
    assertEquals(
      "https://api.github.com/repos/youssef/voice-hub/releases/latest",
      AppUpdateChecker.normalizeUpdateEndpoint("youssef/voice-hub"),
    )
    assertEquals(
      "https://api.github.com/repos/youssef/voice-hub/releases/latest",
      AppUpdateChecker.normalizeUpdateEndpoint("https://github.com/youssef/voice-hub/releases"),
    )
    assertEquals(
      "https://example.com/version.json",
      AppUpdateChecker.normalizeUpdateEndpoint("https://example.com/version.json"),
    )
    assertEquals(
      "http://192.168.1.5:8080/update.json",
      AppUpdateChecker.normalizeUpdateEndpoint("192.168.1.5:8080/update.json"),
    )
    assertNull(AppUpdateChecker.normalizeUpdateEndpoint("   "))

    assertTrue(AppUpdateChecker.isSafeHttpUrl("https://github.com/a/b/releases/download/v1.1/app.apk"))
    assertTrue(AppUpdateChecker.isSafeHttpUrl("http://192.168.1.10/app.apk"))
    assertFalse(AppUpdateChecker.isSafeHttpUrl("javascript:alert(1)"))
    assertFalse(AppUpdateChecker.isSafeHttpUrl("file:///sdcard/app.apk"))
  }

  @Test
  fun appUpdateChecker_comparesSemanticVersionsAccurately() {
    assertTrue(AppUpdateChecker.compareVersions("v1.2.0", "1.0") > 0)
    assertTrue(AppUpdateChecker.compareVersions("v1.10", "1.2") > 0)
    assertEquals(0, AppUpdateChecker.compareVersions("v1.0.0", "1.0"))
    assertTrue(AppUpdateChecker.compareVersions("0.9.5", "1.0") < 0)
  }

  @Test
  fun appUpdateChecker_parsesGithubReleasesAndCustomManifests() {
    val githubApkJson =
      """
      {
        "tag_name": "v1.3.0",
        "html_url": "https://github.com/user/repo/releases/tag/v1.3.0",
        "body": "Added auto update support",
        "assets": [
          {"name": "checksums.txt", "browser_download_url": "https://github.com/user/repo/releases/download/v1.3.0/checksums.txt"},
          {"name": "voicehub-v1.3.0.apk", "browser_download_url": "https://github.com/user/repo/releases/download/v1.3.0/voicehub-v1.3.0.apk"}
        ]
      }
      """.trimIndent()
    val ghParsed = AppUpdateChecker.parseUpdateResponse(githubApkJson, currentVersionCode = 1, currentVersionName = "1.0")
    assertTrue(ghParsed.isUpdateAvailable)
    assertEquals("1.3.0", ghParsed.versionName)
    assertEquals("https://github.com/user/repo/releases/download/v1.3.0/voicehub-v1.3.0.apk", ghParsed.downloadUrl)
    assertEquals("Added auto update support", ghParsed.releaseNotes)

    val githubFallbackJson =
      """
      {
        "tag_name": "v1.0.0",
        "html_url": "https://github.com/user/repo/releases/tag/v1.0.0",
        "assets": []
      }
      """.trimIndent()
    val ghFallback = AppUpdateChecker.parseUpdateResponse(githubFallbackJson, currentVersionCode = 1, currentVersionName = "1.0")
    assertFalse(ghFallback.isUpdateAvailable)
    assertEquals("https://github.com/user/repo/releases/tag/v1.0.0", ghFallback.downloadUrl)

    val customJson =
      """
      {
        "versionCode": 2,
        "versionName": "1.0.1",
        "downloadUrl": "http://192.168.1.50:8080/voicehub.apk",
        "notes": "Bug fixes"
      }
      """.trimIndent()
    val customParsed = AppUpdateChecker.parseUpdateResponse(customJson, currentVersionCode = 1, currentVersionName = "1.0")
    assertTrue(customParsed.isUpdateAvailable)
    assertEquals(2, customParsed.versionCode)
    assertEquals("1.0.1", customParsed.versionName)
    assertEquals("http://192.168.1.50:8080/voicehub.apk", customParsed.downloadUrl)
    assertEquals("Bug fixes", customParsed.releaseNotes)
  }

  @Test
  fun espDiscoveryManager_extractsHostsPrefixesAndInfoPayloads() {
    assertEquals("192.168.1.15", EspDiscoveryManager.extractHost("http://192.168.1.15:80/api"))
    assertEquals("voicehub.local", EspDiscoveryManager.extractHost(" https://voicehub.local "))
    assertNull(EspDiscoveryManager.extractHost("   "))

    assertEquals("192.168.1", EspDiscoveryManager.extractSubnetPrefix("192.168.1.44"))
    assertNull(EspDiscoveryManager.extractSubnetPrefix("not.an.ip"))
    assertNull(EspDiscoveryManager.extractSubnetPrefix("192.168.999.1"))

    val dev =
      EspDiscoveryManager.parseDiscoveredDevice(
        ip = "192.168.1.15",
        body = """{"ip":"192.168.1.15","rssi":-48,"heap":140000,"up":900,"wake":"alexa"}""",
        viaMdns = true,
      )
    assertNotNull(dev)
    assertEquals("192.168.1.15", dev!!.ip)
    assertEquals("alexa", dev.wakeWord)
    assertEquals(-48, dev.rssi)
    assertTrue(dev.viaMdns)

    assertNull(EspDiscoveryManager.parseDiscoveredDevice("192.168.1.1", "<html>Router</html>", false))
  }

  @Test
  fun energyCostCalculator_computesHistoryAndLiveForecasts() {
    val withHistory =
      EnergyCostCalculator.computeForecast(
        liveWatts = 200.0,
        tariffPerKwh = 2.0,
        records =
          listOf(
            DailyEnergyRecord(dateKey = "2026-11-28", outletKwh = listOf(1.0, 0.5, 0.0, 0.0)),
            DailyEnergyRecord(dateKey = "2026-11-29", outletKwh = listOf(2.0, 0.5, 0.0, 0.0)),
            DailyEnergyRecord(dateKey = "2026-11-27", outletKwh = listOf(0.0, 0.0, 0.0, 0.0)),
          ),
      )
    assertTrue(withHistory.basedOnHistory)
    assertEquals(0.4, withHistory.hourlyCostAtLiveLoad, 0.001)
    assertEquals(2.0, withHistory.projectedDailyKwh, 0.001)
    assertEquals(120.0, withHistory.projectedMonthlyCost, 0.01)

    val liveFallback =
      EnergyCostCalculator.computeForecast(
        liveWatts = 500.0,
        tariffPerKwh = 1.5,
        records = emptyList(),
      )
    assertFalse(liveFallback.basedOnHistory)
    assertEquals(0.75, liveFallback.hourlyCostAtLiveLoad, 0.001)
    assertEquals(12.0, liveFallback.projectedDailyKwh, 0.001)
    assertEquals(540.0, liveFallback.projectedMonthlyCost, 0.01)

    assertEquals("12.35 EGP", EnergyCostCalculator.formatMoney(12.346, "EGP"))
    assertEquals("0.500 USD", EnergyCostCalculator.formatMoney(0.5, "USD", decimals = 3))
  }

  @Test
  fun appShortcutSyncManager_buildsLocalizedBoundedShortcuts() {
    val cmds =
      listOf(
        VoiceCommand(id = 7, name = "Turn On My PC"),
        VoiceCommand(id = 8, name = "Ceiling Light ON"),
      )
    val resolved = mapOf(ControlSlot.PC_ON to 7, ControlSlot.CEIL_ON to 8)

    val enSpecs = AppShortcutSyncManager.buildShortcutSpecs(EnglishStrings, cmds, resolved)
    assertEquals(4, enSpecs.size)
    assertEquals(AppShortcutSyncManager.ACTION_EVERYTHING_OFF, enSpecs[0].action)
    assertEquals(AppShortcutSyncManager.ACTION_STRIP_ALL_OFF, enSpecs[1].action)
    assertEquals(AppShortcutSyncManager.ACTION_OPEN_STRIP, enSpecs[2].action)
    assertEquals(AppShortcutSyncManager.ACTION_RUN_COMMAND, enSpecs[3].action)
    assertEquals(7, enSpecs[3].commandId)

    val arSpecs = AppShortcutSyncManager.buildShortcutSpecs(ArabicStrings, emptyList(), emptyMap())
    assertEquals(3, arSpecs.size)
    assertEquals("إطفاء الكل", arSpecs[0].shortLabel)
  }
}
