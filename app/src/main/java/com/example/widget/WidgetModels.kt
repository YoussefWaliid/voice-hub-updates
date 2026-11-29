package com.example.widget

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ControlDeviceKey
import com.example.data.model.DeviceLiveState
import com.example.data.model.DeviceStateSource
import com.example.data.model.StripStatus
import com.example.data.model.VoiceCommand
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.widgetCacheStore: DataStore<Preferences> by
  preferencesDataStore(name = "voice_hub_widget_cache")

@JsonClass(generateAdapter = true)
data class WidgetDeviceSnapshot(
  val key: String,
  val isOn: Boolean? = null,
  val source: String = DeviceStateSource.NONE.name,
  val relayNumber: Int? = null,
  val watts: Float? = null,
) {
  fun toLiveState(): DeviceLiveState =
    DeviceLiveState(
      isOn = isOn,
      source = DeviceStateSource.entries.firstOrNull { it.name == source } ?: DeviceStateSource.NONE,
      relayNumber = relayNumber,
      watts = watts,
    )
}

@JsonClass(generateAdapter = true)
data class WidgetSnapshot(
  val hubOnline: Boolean = false,
  val commands: List<VoiceCommand> = emptyList(),
  val stripStatus: StripStatus? = null,
  val relay1On: Boolean? = null,
  val relay2On: Boolean? = null,
  val devices: List<WidgetDeviceSnapshot> = emptyList(),
  val peakOutletWatts: Map<String, Float> = emptyMap(),
  val clapOn: Boolean? = null,
  val lastLogCursor: Long = 0L,
  val isBusy: Boolean = false,
  val lastError: String = "",
  val statusMessage: String = "",
  val lastUpdatedMs: Long = 0L,
) {
  fun deviceStateFor(device: ControlDeviceKey): DeviceLiveState? =
    devices.firstOrNull { it.key == device.key }?.toLiveState()

  fun peakWattsMap(): Map<Int, Float> =
    buildMap {
      peakOutletWatts.forEach { (k, v) -> k.toIntOrNull()?.let { put(it, v) } }
    }
}

class WidgetSnapshotStore(private val context: Context) {

  private val keySnapshot = stringPreferencesKey("widget_snapshot_json")

  private val moshi: Moshi by lazy {
    Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  }
  private val adapter by lazy { moshi.adapter(WidgetSnapshot::class.java) }

  val snapshotFlow: Flow<WidgetSnapshot> =
    context.widgetCacheStore.data.map { prefs ->
      val raw = prefs[keySnapshot] ?: return@map WidgetSnapshot()
      runCatching { adapter.fromJson(raw) }.getOrNull() ?: WidgetSnapshot()
    }

  suspend fun read(): WidgetSnapshot {
    val raw = context.widgetCacheStore.data.first()[keySnapshot] ?: return WidgetSnapshot()
    return runCatching { adapter.fromJson(raw) }.getOrNull() ?: WidgetSnapshot()
  }

  suspend fun save(snapshot: WidgetSnapshot) {
    val json = adapter.toJson(snapshot)
    context.widgetCacheStore.edit { it[keySnapshot] = json }
  }
}
