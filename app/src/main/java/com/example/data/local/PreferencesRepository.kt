package com.example.data.local

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettingsBackup
import com.example.data.model.ConnectionMode
import com.example.data.model.ControlSlot
import com.example.data.model.RelayMappingMode
import com.example.ui.theme.AppLanguage
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "voice_hub_prefs")

@Immutable
data class UserPreferences(
  val connectionMode: ConnectionMode = ConnectionMode.LOCAL,
  val espHost: String = "",
  val mqttHost: String = PreferencesRepository.DEFAULT_MQTT_HOST,
  val mqttPort: Int = PreferencesRepository.DEFAULT_MQTT_PORT,
  val mqttUser: String = PreferencesRepository.DEFAULT_MQTT_USER,
  val mqttPass: String = PreferencesRepository.DEFAULT_MQTT_PASS,
  val mqttPrefix: String = PreferencesRepository.DEFAULT_MQTT_PREFIX,
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val language: AppLanguage = AppLanguage.ENGLISH,
  val outletNames: Map<Int, String> = emptyMap(),
  val pinnedSlots: Map<ControlSlot, Int> = emptyMap(),
  val trackedDeviceStates: Map<String, Boolean> = emptyMap(),
  val hiddenCommandIds: Set<Int> = emptySet(),
  val categoryOrder: List<String> = emptyList(),
  val openCategories: Set<String> = emptySet(),
  val pollIntervalMs: Long = 2000L,
  val hapticsEnabled: Boolean = true,
  val relayMappingMode: RelayMappingMode = RelayMappingMode.AUTO,
  val detectedDeviceRelays: Map<String, Int> = emptyMap(),
  val updateCheckUrl: String = PreferencesRepository.DEFAULT_UPDATE_REPO,
  val autoCheckUpdates: Boolean = true,
  val skippedUpdateVersion: String = "",
  val lastUpdateCheckMs: Long = 0L,
  val updateEtag: String = "",
  val cachedUpdateJson: String = "",
  val autoSwitchMode: Boolean = false,
  val alertOnHubDisconnect: Boolean = true,
  val energyCurrency: String = "EGP",
  val biometricLockEnabled: Boolean = false,
  val voiceLanguage: String = "ar-EG",
)

class PreferencesRepository(private val context: Context) {

  private object Keys {
    val CONNECTION_MODE = stringPreferencesKey("connection_mode")
    val ESP_HOST = stringPreferencesKey("esp_host")
    val MQTT_HOST = stringPreferencesKey("mqtt_host")
    val MQTT_PORT = intPreferencesKey("mqtt_port")
    val MQTT_USER = stringPreferencesKey("mqtt_user")
    val MQTT_PASS = stringPreferencesKey("mqtt_pass")
    val MQTT_PREFIX = stringPreferencesKey("mqtt_prefix")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val LANGUAGE = stringPreferencesKey("app_language")
    val OUTLET_NAMES = stringPreferencesKey("outlet_names")
    val PINNED_SLOTS = stringPreferencesKey("pinned_slots")
    val TRACKED_STATES = stringPreferencesKey("tracked_states")
    val HIDDEN_COMMANDS = stringPreferencesKey("hidden_commands")
    val CATEGORY_ORDER = stringPreferencesKey("category_order")
    val OPEN_CATEGORIES = stringPreferencesKey("open_categories")
    val POLL_INTERVAL_MS = longPreferencesKey("poll_interval_ms")
    val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    val RELAY_MAPPING_MODE = stringPreferencesKey("relay_mapping_mode")
    val DETECTED_DEVICE_RELAYS = stringPreferencesKey("detected_device_relays")
    val UPDATE_CHECK_URL = stringPreferencesKey("update_check_url")
    val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
    val SKIPPED_UPDATE_VERSION = stringPreferencesKey("skipped_update_version")
    val LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
    val UPDATE_ETAG = stringPreferencesKey("update_etag")
    val CACHED_UPDATE_JSON = stringPreferencesKey("cached_update_json")
    val AUTO_SWITCH_MODE = booleanPreferencesKey("auto_switch_mode")
    val ALERT_ON_HUB_DISCONNECT = booleanPreferencesKey("alert_on_hub_disconnect")
    val ENERGY_CURRENCY = stringPreferencesKey("energy_currency")
    val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
    val VOICE_LANGUAGE = stringPreferencesKey("voice_language")
  }

  val preferencesFlow: Flow<UserPreferences> =
    context.dataStore.data.map { prefs ->
      UserPreferences(
        connectionMode =
          prefs[Keys.CONNECTION_MODE]?.let { name ->
            ConnectionMode.entries.firstOrNull { it.name == name }
          } ?: ConnectionMode.LOCAL,
        espHost = prefs[Keys.ESP_HOST].orEmpty(),
        mqttHost = prefs[Keys.MQTT_HOST] ?: DEFAULT_MQTT_HOST,
        mqttPort = prefs[Keys.MQTT_PORT] ?: DEFAULT_MQTT_PORT,
        mqttUser = prefs[Keys.MQTT_USER] ?: DEFAULT_MQTT_USER,
        mqttPass = prefs[Keys.MQTT_PASS] ?: DEFAULT_MQTT_PASS,
        mqttPrefix = prefs[Keys.MQTT_PREFIX] ?: DEFAULT_MQTT_PREFIX,
        themeMode =
          prefs[Keys.THEME_MODE]?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
          } ?: ThemeMode.SYSTEM,
        language =
          prefs[Keys.LANGUAGE]?.let { name ->
            AppLanguage.entries.firstOrNull { it.name == name }
          } ?: AppLanguage.ENGLISH,
        outletNames = parseIntStringMap(prefs[Keys.OUTLET_NAMES]),
        pinnedSlots = parseSlotMap(prefs[Keys.PINNED_SLOTS]),
        trackedDeviceStates = parseStringBoolMap(prefs[Keys.TRACKED_STATES]),
        hiddenCommandIds = parseIntSet(prefs[Keys.HIDDEN_COMMANDS]),
        categoryOrder = parseStringList(prefs[Keys.CATEGORY_ORDER]),
        openCategories = parseStringList(prefs[Keys.OPEN_CATEGORIES]).toSet(),
        pollIntervalMs = prefs[Keys.POLL_INTERVAL_MS] ?: 2000L,
        hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
        relayMappingMode =
          prefs[Keys.RELAY_MAPPING_MODE]?.let { name ->
            RelayMappingMode.entries.firstOrNull { it.name == name }
          } ?: RelayMappingMode.AUTO,
        detectedDeviceRelays = parseStringIntMap(prefs[Keys.DETECTED_DEVICE_RELAYS]),
        updateCheckUrl = prefs[Keys.UPDATE_CHECK_URL]?.takeIf { it.isNotBlank() } ?: DEFAULT_UPDATE_REPO,
        autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
        skippedUpdateVersion = prefs[Keys.SKIPPED_UPDATE_VERSION].orEmpty(),
        lastUpdateCheckMs = prefs[Keys.LAST_UPDATE_CHECK_MS] ?: 0L,
        updateEtag = prefs[Keys.UPDATE_ETAG].orEmpty(),
        cachedUpdateJson = prefs[Keys.CACHED_UPDATE_JSON].orEmpty(),
        autoSwitchMode = prefs[Keys.AUTO_SWITCH_MODE] ?: false,
        alertOnHubDisconnect = prefs[Keys.ALERT_ON_HUB_DISCONNECT] ?: true,
        energyCurrency = prefs[Keys.ENERGY_CURRENCY]?.takeIf { it.isNotBlank() } ?: "EGP",
        biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: false,
        voiceLanguage = prefs[Keys.VOICE_LANGUAGE]?.takeIf { it.isNotBlank() } ?: "ar-EG",
      )
    }

  suspend fun setBiometricLockEnabled(enabled: Boolean) {
    context.dataStore.edit { it[Keys.BIOMETRIC_LOCK_ENABLED] = enabled }
  }

  suspend fun setVoiceLanguage(tag: String) {
    val clean = tag.trim().ifBlank { "ar-EG" }
    context.dataStore.edit { it[Keys.VOICE_LANGUAGE] = clean }
  }

  suspend fun setConnectionMode(mode: ConnectionMode) {
    context.dataStore.edit { it[Keys.CONNECTION_MODE] = mode.name }
  }

  suspend fun setEspHost(host: String) {
    val sanitized = normalizeHostInput(host)
    context.dataStore.edit { it[Keys.ESP_HOST] = sanitized }
  }

  suspend fun setMqttConfig(
    host: String,
    port: Int,
    user: String,
    pass: String,
    prefix: String,
  ) {
    val cleanHost = normalizeMqttHost(host)
    val cleanPort = port.coerceIn(1, 65535)
    val cleanPrefix = normalizeMqttPrefix(prefix)
    context.dataStore.edit {
      it[Keys.MQTT_HOST] = cleanHost
      it[Keys.MQTT_PORT] = cleanPort
      it[Keys.MQTT_USER] = user.trim()
      it[Keys.MQTT_PASS] = pass
      it[Keys.MQTT_PREFIX] = cleanPrefix
    }
  }

  suspend fun setThemeMode(mode: ThemeMode) {
    context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
  }

  suspend fun setLanguage(language: AppLanguage) {
    context.dataStore.edit { it[Keys.LANGUAGE] = language.name }
  }

  suspend fun setPollIntervalMs(ms: Long) {
    context.dataStore.edit { it[Keys.POLL_INTERVAL_MS] = ms.coerceIn(1000L, 10000L) }
  }

  suspend fun setHapticsEnabled(enabled: Boolean) {
    context.dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
  }

  suspend fun setOutletName(index: Int, name: String) {
    context.dataStore.edit { prefs ->
      val map = parseIntStringMap(prefs[Keys.OUTLET_NAMES]).toMutableMap()
      val trimmed = name.trim()
      if (trimmed.isEmpty()) map.remove(index) else map[index] = trimmed
      prefs[Keys.OUTLET_NAMES] = JSONObject().apply {
        map.forEach { (k, v) -> put(k.toString(), v) }
      }.toString()
    }
  }

  suspend fun pinCommandToSlot(slot: ControlSlot, commandId: Int) {
    context.dataStore.edit { prefs ->
      val map = parseSlotMap(prefs[Keys.PINNED_SLOTS]).toMutableMap()
      // Remove this commandId from any previous slot
      val toRemove = map.filterValues { it == commandId }.keys.toList()
      toRemove.forEach { map.remove(it) }
      map[slot] = commandId
      prefs[Keys.PINNED_SLOTS] = serializeSlotMap(map)
    }
  }

  suspend fun unpinSlot(slot: ControlSlot) {
    context.dataStore.edit { prefs ->
      val map = parseSlotMap(prefs[Keys.PINNED_SLOTS]).toMutableMap()
      map[slot] = -1
      prefs[Keys.PINNED_SLOTS] = serializeSlotMap(map)
    }
  }

  suspend fun setTrackedDeviceState(deviceKey: String, isOn: Boolean) {
    context.dataStore.edit { prefs ->
      val map = parseStringBoolMap(prefs[Keys.TRACKED_STATES]).toMutableMap()
      map[deviceKey] = isOn
      prefs[Keys.TRACKED_STATES] = JSONObject().apply {
        map.forEach { (k, v) -> put(k, v) }
      }.toString()
    }
  }

  suspend fun setRelayMappingMode(mode: RelayMappingMode) {
    context.dataStore.edit { it[Keys.RELAY_MAPPING_MODE] = mode.name }
  }

  suspend fun setDetectedDeviceRelays(relays: Map<String, Int>) {
    context.dataStore.edit { prefs ->
      prefs[Keys.DETECTED_DEVICE_RELAYS] = JSONObject().apply {
        relays.forEach { (k, v) -> put(k, v) }
      }.toString()
    }
  }

  suspend fun setUpdateCheckConfig(url: String, autoCheck: Boolean) {
    val cleanUrl = url.trim()
    context.dataStore.edit {
      val prevUrl = it[Keys.UPDATE_CHECK_URL].orEmpty()
      it[Keys.UPDATE_CHECK_URL] = cleanUrl
      it[Keys.AUTO_CHECK_UPDATES] = autoCheck
      if (prevUrl != cleanUrl) {
        it[Keys.LAST_UPDATE_CHECK_MS] = 0L
        it[Keys.UPDATE_ETAG] = ""
        it[Keys.CACHED_UPDATE_JSON] = ""
      }
    }
  }

  suspend fun setAutoCheckUpdates(enabled: Boolean) {
    context.dataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
  }

  suspend fun setSkippedUpdateVersion(version: String) {
    context.dataStore.edit { it[Keys.SKIPPED_UPDATE_VERSION] = version.trim() }
  }

  suspend fun setUpdateCheckCache(checkedAtMs: Long, etag: String, rawJson: String) {
    context.dataStore.edit {
      it[Keys.LAST_UPDATE_CHECK_MS] = checkedAtMs
      it[Keys.UPDATE_ETAG] = etag
      it[Keys.CACHED_UPDATE_JSON] = rawJson
    }
  }

  suspend fun setAutoSwitchMode(enabled: Boolean) {
    context.dataStore.edit { it[Keys.AUTO_SWITCH_MODE] = enabled }
  }

  suspend fun setAlertOnHubDisconnect(enabled: Boolean) {
    context.dataStore.edit { it[Keys.ALERT_ON_HUB_DISCONNECT] = enabled }
  }

  suspend fun setEnergyCurrency(currency: String) {
    val clean = currency.trim().take(8).ifEmpty { "EGP" }
    context.dataStore.edit { it[Keys.ENERGY_CURRENCY] = clean }
  }

  suspend fun importPreferences(backup: AppSettingsBackup) {
    context.dataStore.edit { prefs ->
      ConnectionMode.entries.firstOrNull { it.name == backup.connectionMode }?.let {
        prefs[Keys.CONNECTION_MODE] = it.name
      }
      if (backup.espHost.isNotBlank()) {
        prefs[Keys.ESP_HOST] = normalizeHostInput(backup.espHost)
      }
      if (backup.mqttHost.isNotBlank()) {
        prefs[Keys.MQTT_HOST] = normalizeMqttHost(backup.mqttHost)
        prefs[Keys.MQTT_PORT] = backup.mqttPort.coerceIn(1, 65535)
        prefs[Keys.MQTT_USER] = backup.mqttUser.trim()
        prefs[Keys.MQTT_PASS] = backup.mqttPass
        prefs[Keys.MQTT_PREFIX] = normalizeMqttPrefix(backup.mqttPrefix)
      }
      ThemeMode.entries.firstOrNull { it.name == backup.themeMode }?.let {
        prefs[Keys.THEME_MODE] = it.name
      }
      AppLanguage.entries.firstOrNull { it.name == backup.language }?.let {
        prefs[Keys.LANGUAGE] = it.name
      }
      prefs[Keys.POLL_INTERVAL_MS] = backup.pollIntervalMs.coerceIn(1000L, 10000L)
      prefs[Keys.HAPTICS_ENABLED] = backup.hapticsEnabled
      RelayMappingMode.entries.firstOrNull { it.name == backup.relayMappingMode }?.let {
        prefs[Keys.RELAY_MAPPING_MODE] = it.name
      }
      prefs[Keys.OUTLET_NAMES] = JSONObject().apply {
        backup.outletNames.forEach { (k, v) ->
          if (k.toIntOrNull() != null && v.isNotBlank()) put(k, v.trim())
        }
      }.toString()
      val validSlots = buildMap {
        backup.pinnedSlots.forEach { (k, v) ->
          ControlSlot.fromKey(k)?.let { slot -> put(slot, v) }
        }
      }
      prefs[Keys.PINNED_SLOTS] = serializeSlotMap(validSlots)
      prefs[Keys.HIDDEN_COMMANDS] = JSONArray().apply {
        backup.hiddenCommandIds.distinct().forEach { put(it) }
      }.toString()
      prefs[Keys.CATEGORY_ORDER] = JSONArray().apply {
        backup.categoryOrder.forEach { put(it) }
      }.toString()
      prefs[Keys.OPEN_CATEGORIES] = JSONArray().apply {
        backup.openCategories.forEach { put(it) }
      }.toString()
      if (backup.updateCheckUrl.isNotBlank()) {
        val cleanUrl = backup.updateCheckUrl.trim()
        if (prefs[Keys.UPDATE_CHECK_URL] != cleanUrl) {
          prefs[Keys.LAST_UPDATE_CHECK_MS] = 0L
          prefs[Keys.UPDATE_ETAG] = ""
          prefs[Keys.CACHED_UPDATE_JSON] = ""
        }
        prefs[Keys.UPDATE_CHECK_URL] = cleanUrl
      }
      prefs[Keys.AUTO_CHECK_UPDATES] = backup.autoCheckUpdates
      prefs[Keys.AUTO_SWITCH_MODE] = backup.autoSwitchMode
      prefs[Keys.ALERT_ON_HUB_DISCONNECT] = backup.alertOnHubDisconnect
      if (backup.energyCurrency.isNotBlank()) {
        prefs[Keys.ENERGY_CURRENCY] = backup.energyCurrency.trim().take(8)
      }
      prefs[Keys.BIOMETRIC_LOCK_ENABLED] = backup.biometricLockEnabled
      if (backup.voiceLanguage.isNotBlank()) {
        prefs[Keys.VOICE_LANGUAGE] = backup.voiceLanguage.trim()
      }
    }
  }

  suspend fun toggleHiddenCommand(commandId: Int) {
    context.dataStore.edit { prefs ->
      val set = parseIntSet(prefs[Keys.HIDDEN_COMMANDS]).toMutableSet()
      if (!set.add(commandId)) set.remove(commandId)
      prefs[Keys.HIDDEN_COMMANDS] = JSONArray().apply { set.forEach { put(it) } }.toString()
    }
  }

  suspend fun setCategoryOrder(order: List<String>) {
    context.dataStore.edit { prefs ->
      prefs[Keys.CATEGORY_ORDER] = JSONArray().apply { order.forEach { put(it) } }.toString()
    }
  }

  suspend fun setOpenCategories(open: Set<String>) {
    context.dataStore.edit { prefs ->
      prefs[Keys.OPEN_CATEGORIES] = JSONArray().apply { open.forEach { put(it) } }.toString()
    }
  }

  private fun parseIntStringMap(raw: String?): Map<Int, String> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
      val obj = JSONObject(raw)
      buildMap {
        obj.keys().forEach { key ->
          key.toIntOrNull()?.let { idx -> put(idx, obj.getString(key)) }
        }
      }
    }.getOrDefault(emptyMap())
  }

  private fun parseSlotMap(raw: String?): Map<ControlSlot, Int> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
      val obj = JSONObject(raw)
      buildMap {
        obj.keys().forEach { key ->
          ControlSlot.fromKey(key)?.let { slot -> put(slot, obj.getInt(key)) }
        }
      }
    }.getOrDefault(emptyMap())
  }

  private fun serializeSlotMap(map: Map<ControlSlot, Int>): String =
    JSONObject().apply { map.forEach { (k, v) -> put(k.key, v) } }.toString()

  private fun parseStringBoolMap(raw: String?): Map<String, Boolean> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
      val obj = JSONObject(raw)
      buildMap { obj.keys().forEach { k -> put(k, obj.getBoolean(k)) } }
    }.getOrDefault(emptyMap())
  }

  private fun parseStringIntMap(raw: String?): Map<String, Int> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
      val obj = JSONObject(raw)
      buildMap { obj.keys().forEach { k -> put(k, obj.getInt(k)) } }
    }.getOrDefault(emptyMap())
  }

  private fun parseIntSet(raw: String?): Set<Int> {
    if (raw.isNullOrBlank()) return emptySet()
    return runCatching {
      val arr = JSONArray(raw)
      buildSet { for (i in 0 until arr.length()) add(arr.getInt(i)) }
    }.getOrDefault(emptySet())
  }

  private fun parseStringList(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList { for (i in 0 until arr.length()) add(arr.getString(i)) }
    }.getOrDefault(emptyList())
  }

  companion object {
    const val DEFAULT_MQTT_HOST = "bc11c1a6.ala.eu-central-1.emqxsl.com"
    const val DEFAULT_MQTT_PORT = 8883
    const val DEFAULT_MQTT_USER = "admin"
    const val DEFAULT_MQTT_PASS = "12345678"
    const val DEFAULT_MQTT_PREFIX = "youssef-va-4827"
    const val DEFAULT_UPDATE_REPO = "YoussefWaliid/voice-hub-updates"

    fun normalizeHostInput(input: String): String {
      var trimmed = input.trim()
      if (trimmed.isEmpty()) return ""
      trimmed = trimmed.removeSuffix("/")
      if (!trimmed.startsWith("http://", ignoreCase = true) &&
        !trimmed.startsWith("https://", ignoreCase = true)
      ) {
        trimmed = "http://$trimmed"
      }
      return trimmed
    }

    fun normalizeMqttHost(input: String): String =
      input
        .trim()
        .removePrefix("ssl://")
        .removePrefix("mqtts://")
        .removePrefix("mqtt://")
        .removePrefix("http://")
        .removePrefix("https://")
        .trimEnd('/')

    fun normalizeMqttPrefix(input: String): String =
      input.trim().trim('/')
  }
}
