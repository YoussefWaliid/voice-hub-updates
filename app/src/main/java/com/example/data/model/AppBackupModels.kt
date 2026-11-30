package com.example.data.model

import androidx.compose.runtime.Immutable
import com.squareup.moshi.JsonClass

@Immutable
@JsonClass(generateAdapter = true)
data class AppSettingsBackup(
  val connectionMode: String = ConnectionMode.LOCAL.name,
  val espHost: String = "",
  val mqttHost: String = "",
  val mqttPort: Int = 8883,
  val mqttUser: String = "",
  val mqttPass: String = "",
  val mqttPrefix: String = "",
  val themeMode: String = "SYSTEM",
  val language: String = "ENGLISH",
  val pollIntervalMs: Long = 2000L,
  val hapticsEnabled: Boolean = true,
  val relayMappingMode: String = RelayMappingMode.AUTO.name,
  val outletNames: Map<String, String> = emptyMap(),
  val pinnedSlots: Map<String, Int> = emptyMap(),
  val hiddenCommandIds: List<Int> = emptyList(),
  val categoryOrder: List<String> = emptyList(),
  val openCategories: List<String> = emptyList(),
  val updateCheckUrl: String = "",
  val autoCheckUpdates: Boolean = true,
  val autoSwitchMode: Boolean = false,
  val alertOnHubDisconnect: Boolean = true,
  val energyCurrency: String = "EGP",
  val biometricLockEnabled: Boolean = false,
  val voiceLanguage: String = "ar-EG",
)

@Immutable
@JsonClass(generateAdapter = true)
data class FullAppBackupPayload(
  val app: String = "voice-hub-app-settings",
  val version: Int = 1,
  val exported: String = "",
  val settings: AppSettingsBackup = AppSettingsBackup(),
  val stripConfig: StripFeatureConfig = StripFeatureConfig(),
)
