package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.CommandStep
import com.example.data.model.ControlSlot
import com.example.data.model.DeviceStateInference
import com.example.data.model.StripFeatureConfig
import com.example.data.model.VoiceCommand
import com.example.service.DirectStripService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Voice Hub", appName)
  }

  @Test
  fun `MainActivity launches permission and speech activity result contracts without requestCode crash`() {
    val controller = Robolectric.buildActivity(MainActivity::class.java).create()
    val activity = controller.get()
    val permLauncher =
      activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val speechLauncher =
      activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    controller.start().resume()
    permLauncher.launch(Manifest.permission.RECORD_AUDIO)
    permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    speechLauncher.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH))
  }

  @Test
  fun `DirectStripService handles start and stop intents safely`() {
    val controller = Robolectric.buildService(DirectStripService::class.java).create()
    val service = controller.get()
    service.onStartCommand(Intent(service, DirectStripService::class.java).setAction(DirectStripService.ACTION_START), 0, 1)
    service.onStartCommand(Intent(service, DirectStripService::class.java).setAction(DirectStripService.ACTION_STOP), 0, 2)
    controller.destroy()
  }

  @Test
  fun `Everything Off protects Hub outlet 4 by default`() {
    val defaultCfg = StripFeatureConfig()
    assertEquals(3, DeviceStateInference.resolveProtectedHubOutletIndex(defaultCfg))
    assertEquals(-1, DeviceStateInference.resolveProtectedHubOutletIndex(defaultCfg.copy(keepHubOutletOnInEverythingOff = false)))
  }

  @Test
  fun `PC strip outlet detection matches name and bound PC command step`() {
    val outletNames = mapOf(0 to "TV", 1 to "PC", 2 to "كمبيوتر", 3 to "Hub")
    assertFalse(DeviceStateInference.isPcStripOutlet(0, outletNames, emptyList(), emptyMap()))
    assertTrue(DeviceStateInference.isPcStripOutlet(1, outletNames, emptyList(), emptyMap()))
    assertTrue(DeviceStateInference.isPcStripOutlet(2, outletNames, emptyList(), emptyMap()))
    assertFalse(DeviceStateInference.isPcStripOutlet(3, outletNames, emptyList(), emptyMap()))

    val pcCmd = VoiceCommand(id = 42, name = "Shutdown Rig", steps = listOf(CommandStep(type = "strip", `val` = "1:off")))
    assertTrue(
      DeviceStateInference.isPcStripOutlet(
        outletIndex = 0,
        outletNames = mapOf(0 to "Outlet 1"),
        commands = listOf(pcCmd),
        resolvedSlots = mapOf(ControlSlot.PC_OFF to 42),
      ),
    )
  }

  @Test
  fun `default voice speech language is Egyptian Arabic ar-EG`() {
    assertEquals("ar-EG", com.example.data.local.UserPreferences().voiceLanguage)
  }
}
