package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.remote.DirectStripServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

object DirectStripNotifications {
  const val CHANNEL_SERVER = "voicehub_direct_strip_server"
  const val CHANNEL_ALERTS = "voicehub_strip_alerts"
  const val SERVER_NOTIFICATION_ID = 10086

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val nm = context.getSystemService(NotificationManager::class.java) ?: return
    if (nm.getNotificationChannel(CHANNEL_SERVER) == null) {
      nm.createNotificationChannel(
        NotificationChannel(
          CHANNEL_SERVER,
          "Direct Power Strip Server",
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = "Keeps local port 10086 open for direct MTTL-W01 control."
        },
      )
    }
    if (nm.getNotificationChannel(CHANNEL_ALERTS) == null) {
      nm.createNotificationChannel(
        NotificationChannel(
          CHANNEL_ALERTS,
          "Power Strip Alerts & Protections",
          NotificationManager.IMPORTANCE_HIGH,
        ).apply {
          description = "Power automation notifications, overload trips, and schedule triggers."
        },
      )
    }
  }

  fun canPostNotifications(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
  }

  fun postAlert(context: Context, id: Int, title: String, body: String, isUrgent: Boolean) {
    if (!canPostNotifications(context)) return
    ensureChannels(context)
    val openIntent =
      PendingIntent.getActivity(
        context,
        id,
        Intent(context, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val notif =
      NotificationCompat.Builder(context, CHANNEL_ALERTS)
        .setSmallIcon(R.drawable.ic_widget_bolt)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(if (isUrgent) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .setContentIntent(openIntent)
        .build()
    runCatching {
      context.getSystemService(NotificationManager::class.java)?.notify(id, notif)
    }
  }
}

class DirectStripService : Service() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var observerJob: Job? = null

  override fun onCreate() {
    super.onCreate()
    DirectStripNotifications.ensureChannels(this)
    DirectStripServer.start()
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      DirectStripServer.stop()
      runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
      stopSelf()
      return START_NOT_STICKY
    }

    val notification = buildServerNotification(DirectStripServer.state.value)
    val startedFg =
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          startForeground(
            DirectStripNotifications.SERVER_NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
          )
        } else {
          startForeground(DirectStripNotifications.SERVER_NOTIFICATION_ID, notification)
        }
      }.isSuccess

    if (!startedFg) {
      // Never return START_STICKY or leave startForegroundService unpromoted on API 34+
      // (which triggers ForegroundServiceDidNotStartInTimeException). Keep in-app server running.
      DirectStripServer.start()
      stopSelf()
      return START_NOT_STICKY
    }

    DirectStripServer.start()
    observerJob?.cancel()
    observerJob =
      serviceScope.launch {
        DirectStripServer.state
          .map { Triple(it.isConnected, it.phoneIp, it.stripMac) }
          .distinctUntilChanged()
          .collect {
            runCatching {
              val nm = getSystemService(NotificationManager::class.java) ?: return@collect
              nm.notify(
                DirectStripNotifications.SERVER_NOTIFICATION_ID,
                buildServerNotification(DirectStripServer.state.value),
              )
            }
          }
      }

    return START_STICKY
  }

  private fun buildServerNotification(st: com.example.data.model.DirectStripServerState): Notification {
    val openIntent =
      PendingIntent.getActivity(
        this,
        10,
        Intent(this, MainActivity::class.java).apply {
          flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val stopIntent =
      PendingIntent.getService(
        this,
        11,
        Intent(this, DirectStripService::class.java).setAction(ACTION_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val title =
      if (st.isConnected) "Direct Strip Connected (${st.stripMac.takeLast(6)})"
      else "Direct Strip Server Listening"
    val body =
      if (st.isConnected) "Local IP ${st.phoneIp}:10086 · Controlling MTTL-W01 directly"
      else "Listening on ${st.phoneIp.ifEmpty { "Wi-Fi" }}:10086 for MTTL-W01"
    return NotificationCompat.Builder(this, DirectStripNotifications.CHANNEL_SERVER)
      .setSmallIcon(R.drawable.ic_widget_bolt)
      .setContentTitle(title)
      .setContentText(body)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setContentIntent(openIntent)
      .addAction(0, "Stop", stopIntent)
      .build()
  }

  override fun onDestroy() {
    observerJob?.cancel()
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null

  companion object {
    const val ACTION_START = "com.example.service.ACTION_DIRECT_STRIP_START"
    const val ACTION_STOP = "com.example.service.ACTION_DIRECT_STRIP_STOP"

    fun start(context: Context) {
      val intent = Intent(context, DirectStripService::class.java).setAction(ACTION_START)
      runCatching {
        ContextCompat.startForegroundService(context, intent)
      }
    }

    fun stop(context: Context) {
      val intent = Intent(context, DirectStripService::class.java).setAction(ACTION_STOP)
      runCatching { context.stopService(intent) }
      DirectStripServer.stop()
    }
  }
}
