package com.example.widget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.R
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Short-lived foreground service (shortService) triggered directly from Glance widget PendingIntents.
 * Running inside a foreground service guarantees OS background network exemptions on strict OEMs
 * (ColorOS, MIUI, OneUI, Android 14-16) even when the main activity has been closed or frozen.
 */
class WidgetActionService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val activeJobs = AtomicInteger(0)
  @Volatile private var lastStartId: Int = 0

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    ensureChannel()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    lastStartId = startId
    promoteForeground()

    if (intent == null) {
      finishIfIdle()
      return START_NOT_STICKY
    }

    activeJobs.incrementAndGet()
    serviceScope.launch {
      try {
        when (intent.action) {
          ACTION_REFRESH -> VoiceHubWidgetController.refresh(applicationContext)
          ACTION_REFRESH_CONTROL -> VoiceHubWidgetController.refreshControl(applicationContext)
          ACTION_TOGGLE_OUTLET -> {
            val idx = intent.getIntExtra(EXTRA_OUTLET_INDEX, -1)
            if (idx in 0..3) {
              VoiceHubWidgetController.toggleOutlet(applicationContext, idx)
            }
          }
          ACTION_STRIP_ALL -> {
            val turnOn = intent.getBooleanExtra(EXTRA_TURN_ON, false)
            VoiceHubWidgetController.stripAll(applicationContext, turnOn)
          }
          ACTION_TOGGLE_DEVICE -> {
            val key = intent.getStringExtra(EXTRA_DEVICE_KEY).orEmpty()
            if (key.isNotBlank()) {
              VoiceHubWidgetController.toggleDevice(applicationContext, key)
            }
          }
          ACTION_TOGGLE_CLAP -> VoiceHubWidgetController.toggleClap(applicationContext)
          ACTION_EVERYTHING_OFF -> VoiceHubWidgetController.everythingOff(applicationContext)
        }
      } finally {
        finishIfIdle()
      }
    }
    return START_NOT_STICKY
  }

  override fun onTimeout(startId: Int) {
    serviceScope.cancel()
    stopForegroundCompat()
    stopSelf(startId)
  }

  override fun onDestroy() {
    serviceScope.cancel()
    super.onDestroy()
  }

  private fun promoteForeground() {
    val notification = buildNotification()
    val fgsType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
      } else {
        0
      }
    runCatching {
      ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }
  }

  private fun finishIfIdle() {
    if (activeJobs.decrementAndGet() <= 0) {
      activeJobs.set(0)
      stopForegroundCompat()
      stopSelf(lastStartId)
    }
  }

  private fun stopForegroundCompat() {
    runCatching {
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }
  }

  private fun ensureChannel() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val nm = getSystemService(NotificationManager::class.java) ?: return
    if (nm.getNotificationChannel(CHANNEL_ID) != null) return
    val channel =
      NotificationChannel(
        CHANNEL_ID,
        getString(R.string.widget_strip_label),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        setShowBadge(false)
        setSound(null, null)
        enableVibration(false)
      }
    nm.createNotificationChannel(channel)
  }

  private fun buildNotification(): Notification =
    NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_widget_power)
      .setContentTitle(getString(R.string.app_name))
      .setContentText(getString(R.string.widget_strip_label))
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setSilent(true)
      .setOngoing(true)
      .build()

  companion object {
    private const val CHANNEL_ID = "voicehub_widget_actions"
    private const val NOTIFICATION_ID = 48271

    const val ACTION_REFRESH = "com.example.widget.ACTION_REFRESH"
    const val ACTION_REFRESH_CONTROL = "com.example.widget.ACTION_REFRESH_CONTROL"
    const val ACTION_TOGGLE_OUTLET = "com.example.widget.ACTION_TOGGLE_OUTLET"
    const val ACTION_STRIP_ALL = "com.example.widget.ACTION_STRIP_ALL"
    const val ACTION_TOGGLE_DEVICE = "com.example.widget.ACTION_TOGGLE_DEVICE"
    const val ACTION_TOGGLE_CLAP = "com.example.widget.ACTION_TOGGLE_CLAP"
    const val ACTION_EVERYTHING_OFF = "com.example.widget.ACTION_EVERYTHING_OFF"

    const val EXTRA_OUTLET_INDEX = "outlet_index"
    const val EXTRA_TURN_ON = "turn_on"
    const val EXTRA_DEVICE_KEY = "device_key"

    fun refreshIntent(context: Context): Intent =
      Intent(context, WidgetActionService::class.java).apply {
        action = ACTION_REFRESH
        data = Uri.parse("voicehub://widget/strip/refresh")
      }

    fun refreshControlIntent(context: Context): Intent =
      Intent(context, WidgetActionService::class.java).apply {
        action = ACTION_REFRESH_CONTROL
        data = Uri.parse("voicehub://widget/control/refresh")
      }

    fun toggleOutletIntent(context: Context, outletIndex: Int): Intent =
      Intent(context, WidgetActionService::class.java).apply {
        action = ACTION_TOGGLE_OUTLET
        data = Uri.parse("voicehub://widget/strip/outlet/$outletIndex")
        putExtra(EXTRA_OUTLET_INDEX, outletIndex)
      }

    fun stripAllIntent(context: Context, turnOn: Boolean): Intent =
      Intent(context, WidgetActionService::class.java).apply {
        action = ACTION_STRIP_ALL
        data = Uri.parse("voicehub://widget/strip/all/${if (turnOn) "on" else "off"}")
        putExtra(EXTRA_TURN_ON, turnOn)
      }

    fun toggleDeviceIntent(context: Context, deviceKey: String): Intent =
      Intent(context, WidgetActionService::class.java).apply {
        action = ACTION_TOGGLE_DEVICE
        data = Uri.parse("voicehub://widget/control/device/$deviceKey")
        putExtra(EXTRA_DEVICE_KEY, deviceKey)
      }

    fun toggleClapIntent(context: Context): Intent =
      Intent(context, WidgetActionService::class.java).apply {
        action = ACTION_TOGGLE_CLAP
        data = Uri.parse("voicehub://widget/control/clap")
      }

    fun everythingOffIntent(context: Context): Intent =
      Intent(context, WidgetActionService::class.java).apply {
        action = ACTION_EVERYTHING_OFF
        data = Uri.parse("voicehub://widget/control/everything_off")
      }
  }
}
