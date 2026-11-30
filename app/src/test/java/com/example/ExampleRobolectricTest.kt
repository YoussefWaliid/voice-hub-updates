package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.test.core.app.ApplicationProvider
import com.example.service.DirectStripService
import org.junit.Assert.assertEquals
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
}
