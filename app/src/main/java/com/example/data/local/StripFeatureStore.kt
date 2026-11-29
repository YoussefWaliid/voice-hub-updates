package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.DailyEnergyRecord
import com.example.data.model.StripAlertEvent
import com.example.data.model.StripConnectionMode
import com.example.data.model.StripFeatureConfig
import com.example.data.model.StripLayoutMode
import com.example.data.model.StripOutlet
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.stripFeatureDataStore: DataStore<Preferences> by preferencesDataStore(name = "strip_feature_store")

class StripFeatureStore(private val context: Context) {

  private val moshi: Moshi =
    Moshi.Builder()
      .addLast(KotlinJsonAdapterFactory())
      .build()

  private val adapter = moshi.adapter(StripFeatureConfig::class.java)

  private object Keys {
    val FEATURE_CONFIG_JSON = stringPreferencesKey("feature_config_json")
    val LAST_WH_BASE_JSON = stringPreferencesKey("last_wh_base_json")
  }

  val configFlow: Flow<StripFeatureConfig> =
    context.stripFeatureDataStore.data.map { prefs ->
      val raw = prefs[Keys.FEATURE_CONFIG_JSON]
      if (raw.isNullOrBlank()) {
        StripFeatureConfig()
      } else {
        runCatching { adapter.fromJson(raw) }.getOrNull()?.normalized() ?: StripFeatureConfig()
      }
    }

  suspend fun updateConfig(transform: (StripFeatureConfig) -> StripFeatureConfig) {
    context.stripFeatureDataStore.edit { prefs ->
      val current =
        prefs[Keys.FEATURE_CONFIG_JSON]?.let { raw ->
          runCatching { adapter.fromJson(raw) }.getOrNull()?.normalized()
        } ?: StripFeatureConfig()
      val next = transform(current).normalized()
      prefs[Keys.FEATURE_CONFIG_JSON] = adapter.toJson(next)
    }
  }

  suspend fun replaceConfig(config: StripFeatureConfig) {
    context.stripFeatureDataStore.edit { prefs ->
      prefs[Keys.FEATURE_CONFIG_JSON] = adapter.toJson(config.normalized())
    }
  }

  suspend fun setConnectionMode(mode: StripConnectionMode) =
    updateConfig { it.copy(connectionMode = mode) }

  suspend fun setLayoutMode(mode: StripLayoutMode) =
    updateConfig { it.copy(layoutMode = mode) }

  suspend fun setStripName(name: String) {
    val clean = name.trim().ifEmpty { "Outlet LG" }
    updateConfig { it.copy(stripName = clean) }
  }

  suspend fun setTariff(egpPerKwh: Double) {
    updateConfig { it.copy(tariffEgpPerKwh = egpPerKwh.coerceIn(0.01, 100.0)) }
  }

  suspend fun recordTelemetryEnergy(
    outlets: List<StripOutlet>,
    elapsedSeconds: Double,
    nowMs: Long = System.currentTimeMillis(),
  ) {
    if (outlets.isEmpty()) return
    val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))

    context.stripFeatureDataStore.edit { prefs ->
      val current =
        prefs[Keys.FEATURE_CONFIG_JSON]?.let { raw ->
          runCatching { adapter.fromJson(raw) }.getOrNull()?.normalized()
        } ?: StripFeatureConfig()

      val prevWhRaw = prefs[Keys.LAST_WH_BASE_JSON].orEmpty()
      val prevWh =
        prevWhRaw
          .split(',')
          .mapNotNull { it.toLongOrNull() }
          .takeIf { it.size == 4 }

      val deltaOutletKwh = DoubleArray(4)
      val nextWh = LongArray(4)

      for (i in 0..3) {
        val o = outlets.getOrNull(i) ?: StripOutlet()
        nextWh[i] = o.wh
        val whDelta =
          if (prevWh != null && o.wh >= prevWh[i] && (o.wh - prevWh[i]) in 1..50_000L) {
            (o.wh - prevWh[i]) / 1000.0
          } else {
            // Fall back to live watts integration when hardware Wh counter hasn't incremented yet
            if (o.isOn && o.w > 0.2f && elapsedSeconds in 0.2..60.0) {
              (o.w.toDouble() * elapsedSeconds) / 3_600_000.0
            } else {
              0.0
            }
          }
        deltaOutletKwh[i] = whDelta
      }

      prefs[Keys.LAST_WH_BASE_JSON] = nextWh.joinToString(",")

      val anyGain = deltaOutletKwh.any { it > 0.0 }
      if (!anyGain && current.dailyEnergyHistory.any { it.dateKey == dateKey }) {
        return@edit
      }

      val history = current.dailyEnergyHistory.toMutableList()
      val idx = history.indexOfFirst { it.dateKey == dateKey }
      if (idx >= 0) {
        val existing = history[idx]
        val updatedOutlets =
          (0..3).map { i -> existing.outletKwh.getOrElse(i) { 0.0 } + deltaOutletKwh[i] }
        history[idx] = existing.copy(outletKwh = updatedOutlets)
      } else {
        history.add(
          DailyEnergyRecord(
            dateKey = dateKey,
            outletKwh = deltaOutletKwh.toList(),
          ),
        )
      }
      val trimmed = history.sortedBy { it.dateKey }.takeLast(180)
      val updatedConfig = current.copy(dailyEnergyHistory = trimmed).normalized()
      prefs[Keys.FEATURE_CONFIG_JSON] = adapter.toJson(updatedConfig)
    }
  }

  suspend fun appendAlert(title: String, detail: String, isWarning: Boolean = false) {
    val now = System.currentTimeMillis()
    updateConfig { cfg ->
      val event =
        StripAlertEvent(
          id = now,
          timestampMs = now,
          title = title,
          detail = detail,
          isWarning = isWarning,
          unread = true,
        )
      cfg.copy(alerts = (listOf(event) + cfg.alerts).take(60))
    }
  }

  suspend fun markAllAlertsRead() {
    updateConfig { cfg ->
      cfg.copy(alerts = cfg.alerts.map { it.copy(unread = false) })
    }
  }

  suspend fun clearAlerts() {
    updateConfig { cfg -> cfg.copy(alerts = emptyList()) }
  }

  private fun StripFeatureConfig.normalized(): StripFeatureConfig {
    val fixedSmart =
      (0..3).map { idx ->
        smartTimers.firstOrNull { it.outletIndex == idx } ?: com.example.data.model.SmartTimerOutletConfig(idx)
      }
    val fixedAuto =
      (0..3).map { idx ->
        autoTimers.firstOrNull { it.outletIndex == idx } ?: com.example.data.model.AutoTimerRule(idx)
      }
    return copy(
      stripName = stripName.ifBlank { "Outlet LG" },
      smartTimers = fixedSmart,
      autoTimers = fixedAuto,
    )
  }
}
