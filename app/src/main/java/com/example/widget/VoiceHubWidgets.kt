package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.RemoteViews
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import com.example.R
import com.example.data.local.PreferencesRepository
import kotlinx.coroutines.flow.first

class VoiceHubStripWidget : GlanceAppWidget() {
  override val sizeMode: SizeMode = SizeMode.Exact

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val appCtx = context.applicationContext
    val prefsRepo = PreferencesRepository(appCtx)
    val store = WidgetSnapshotStore(appCtx)
    val initialPrefs = prefsRepo.preferencesFlow.first()
    val initialSnap = store.read()

    provideContent {
      val prefs by prefsRepo.preferencesFlow.collectAsState(initial = initialPrefs)
      val snapshot by store.snapshotFlow.collectAsState(initial = initialSnap)
      val palette = WidgetPalette.fromTheme(prefs.themeMode)
      val s = prefs.widgetStrings()
      val isCompactHeight = LocalSize.current.height < 185.dp

      GlanceTheme {
        PowerStripWidgetCard(
          prefs = prefs,
          snapshot = snapshot,
          palette = palette,
          s = s,
          isCompactHeight = isCompactHeight,
        )
      }
    }
  }

  override fun onCompositionError(
    context: Context,
    glanceId: GlanceId,
    appWidgetId: Int,
    throwable: Throwable,
  ) {
    val fallback = RemoteViews(context.packageName, R.layout.widget_loading)
    AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
  }
}

class VoiceHubStripWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = VoiceHubStripWidget()
}

class VoiceHubControlWidget : GlanceAppWidget() {
  override val sizeMode: SizeMode = SizeMode.Exact

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val appCtx = context.applicationContext
    val prefsRepo = PreferencesRepository(appCtx)
    val store = WidgetSnapshotStore(appCtx)
    val initialPrefs = prefsRepo.preferencesFlow.first()
    val initialSnap = store.read()

    provideContent {
      val prefs by prefsRepo.preferencesFlow.collectAsState(initial = initialPrefs)
      val snapshot by store.snapshotFlow.collectAsState(initial = initialSnap)
      val palette = WidgetPalette.fromTheme(prefs.themeMode)
      val s = prefs.widgetStrings()
      val isCompactHeight = LocalSize.current.height < 165.dp

      GlanceTheme {
        ControlWidgetCard(
          prefs = prefs,
          snapshot = snapshot,
          palette = palette,
          s = s,
          isCompactHeight = isCompactHeight,
        )
      }
    }
  }

  override fun onCompositionError(
    context: Context,
    glanceId: GlanceId,
    appWidgetId: Int,
    throwable: Throwable,
  ) {
    val fallback = RemoteViews(context.packageName, R.layout.widget_loading)
    AppWidgetManager.getInstance(context).updateAppWidget(appWidgetId, fallback)
  }
}

class VoiceHubControlWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = VoiceHubControlWidget()
}
