package com.example.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import com.example.data.local.PreferencesRepository
import com.example.data.local.StripFeatureStore
import com.example.data.local.UserPreferences
import com.example.data.model.ConnectionMode
import com.example.data.model.StripConnectionMode
import com.example.data.model.StripOutlet
import com.example.data.model.StripStatus
import com.example.data.remote.DirectStripServer
import com.example.data.remote.HttpStatusException
import com.example.data.remote.MqttClientManager
import com.example.data.remote.MqttConfig
import com.example.data.remote.MqttSnapshot
import com.example.data.remote.VoiceHubRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object VoiceHubWidgetUpdater {
  suspend fun updateAll(context: Context) {
    runCatching { VoiceHubStripWidget().updateAll(context) }
  }
}

object VoiceHubWidgetController {

  private val actionMutex = Mutex()
  private val stripSubscribeTopics = listOf("status", "state/strip", "result")

  private fun UserPreferences.toMqttConfig(): MqttConfig =
    MqttConfig(
      host = mqttHost,
      port = mqttPort,
      username = mqttUser,
      password = mqttPass,
      prefix = mqttPrefix,
    )

  suspend fun refresh(context: Context) {
    runAndSync(context) { prefs, stripCfg, snapshot, repo, mqtt ->
      if (stripCfg.connectionMode == StripConnectionMode.DIRECT_LAN) {
        val st = DirectStripServer.state.value
        if (!st.isListening) DirectStripServer.start()
        if (st.isConnected) {
          DirectStripServer.requestRefreshNow()
          delay(250L)
        }
        val latest = DirectStripServer.state.value
        snapshot.copy(
          hubOnline = latest.isConnected,
          stripStatus = latest.stripStatus ?: snapshot.stripStatus?.copy(on = false),
          isBusy = false,
          lastError = if (latest.isConnected) "" else "Direct Offline",
        )
      } else {
        fetchStripSnapshot(prefs, snapshot, repo, mqtt)
      }
    }
  }

  suspend fun toggleOutlet(context: Context, outletIndex: Int) {
    if (outletIndex !in 0..3) return
    runAndSync(context) { prefs, stripCfg, initialSnapshot, repo, mqtt ->
      if (stripCfg.connectionMode == StripConnectionMode.DIRECT_LAN) {
        val direct = DirectStripServer.state.value
        if (!direct.isConnected) {
          return@runAndSync initialSnapshot.copy(hubOnline = false, lastError = "Direct Offline")
        }
        val res = DirectStripServer.sendOnoff(outletIndex + 1, "toggle")
        if (res.isSuccess) {
          delay(250L)
          val latest = DirectStripServer.state.value
          initialSnapshot.copy(
            hubOnline = latest.isConnected,
            stripStatus = latest.stripStatus ?: initialSnapshot.stripStatus,
            lastError = "",
          )
        } else {
          initialSnapshot.copy(hubOnline = false, lastError = res.exceptionOrNull()?.message ?: "Direct fail")
        }
      } else if (prefs.connectionMode == ConnectionMode.REMOTE) {
        val mqttCfg = prefs.toMqttConfig()
        if (!mqttCfg.isValid) {
          return@runAndSync initialSnapshot.copy(hubOnline = false, lastError = "No MQTT")
        }
        var chosenNextOn: Boolean? = null
        val res =
          mqtt.executeOneShot(
            config = mqttCfg,
            subscribeSubTopics = stripSubscribeTopics,
            publishResolver = { retainedSnap ->
              val liveStrip = retainedSnap.stripStatus ?: initialSnapshot.stripStatus
              val action =
                if (liveStrip != null && liveStrip.on) {
                  val curOn = liveStrip.o.getOrNull(outletIndex)?.isOn == true
                  val nextOn = !curOn
                  chosenNextOn = nextOn
                  if (nextOn) "on" else "off"
                } else {
                  "toggle"
                }
              "cmd/strip" to "${outletIndex + 1}:$action"
            },
            waitAfterPublishMs = 1_800L,
          )
        val merged = mergeMqttStripSnapshot(initialSnapshot, res)
        val mqttSnap = res.getOrNull()
        val ok = res.isSuccess && mqttSnap != null && mqttSnap.brokerConnected && mqttSnap.lastError == null
        if (ok) {
          val expectedOn =
            chosenNextOn
              ?: !(merged.stripStatus?.o?.getOrNull(outletIndex)?.isOn == true)
          val syncedStrip = ensureOutletState(merged.stripStatus, outletIndex, expectedOn)
          merged.copy(hubOnline = true, stripStatus = syncedStrip, lastError = "")
        } else {
          merged
        }
      } else {
        if (prefs.espHost.isBlank()) {
          return@runAndSync initialSnapshot.copy(hubOnline = false, lastError = "No IP")
        }
        val knownStrip = initialSnapshot.stripStatus
        val hasKnownState = initialSnapshot.hubOnline && knownStrip != null && knownStrip.on
        val expectedNextOn: Boolean? =
          if (hasKnownState) !(knownStrip!!.o.getOrNull(outletIndex)?.isOn == true) else null
        val action =
          if (expectedNextOn != null) (if (expectedNextOn) "on" else "off") else "toggle"

        val cmdRes = repo.setStripOutlet(outletIndex + 1, action)
        if (cmdRes.isSuccess) {
          delay(220L)
          val freshStrip = repo.getStripStatus().getOrNull()
          val nextStrip =
            freshStrip
              ?: if (expectedNextOn != null) {
                ensureOutletState(knownStrip, outletIndex, expectedNextOn)
              } else {
                val cur = knownStrip?.o?.getOrNull(outletIndex)?.isOn == true
                ensureOutletState(knownStrip, outletIndex, !cur)
              }
          initialSnapshot.copy(
            hubOnline = true,
            stripStatus = nextStrip,
            lastError = "",
          )
        } else {
          handleLocalFailure(initialSnapshot, cmdRes.exceptionOrNull())
        }
      }
    }
  }

  suspend fun stripAll(context: Context, turnOn: Boolean) {
    runAndSync(context) { prefs, stripCfg, initialSnapshot, repo, mqtt ->
      val nextAction = if (turnOn) "on" else "off"

      if (stripCfg.connectionMode == StripConnectionMode.DIRECT_LAN) {
        val direct = DirectStripServer.state.value
        if (!direct.isConnected) {
          return@runAndSync initialSnapshot.copy(hubOnline = false, lastError = "Direct Offline")
        }
        val res = DirectStripServer.sendOnoff(0, nextAction)
        if (res.isSuccess) {
          delay(250L)
          val latest = DirectStripServer.state.value
          initialSnapshot.copy(
            hubOnline = latest.isConnected,
            stripStatus = latest.stripStatus ?: initialSnapshot.stripStatus,
            lastError = "",
          )
        } else {
          initialSnapshot.copy(hubOnline = false, lastError = res.exceptionOrNull()?.message ?: "Direct fail")
        }
      } else if (prefs.connectionMode == ConnectionMode.REMOTE) {
        val mqttCfg = prefs.toMqttConfig()
        if (!mqttCfg.isValid) {
          return@runAndSync initialSnapshot.copy(hubOnline = false, lastError = "No MQTT")
        }
        val res =
          mqtt.executeOneShot(
            config = mqttCfg,
            publishSubTopic = "cmd/strip",
            publishPayload = "0:$nextAction",
            subscribeSubTopics = stripSubscribeTopics,
            waitAfterPublishMs = 1_800L,
          )
        val merged = mergeMqttStripSnapshot(initialSnapshot, res)
        val mqttSnap = res.getOrNull()
        val ok = res.isSuccess && mqttSnap != null && mqttSnap.brokerConnected && mqttSnap.lastError == null
        if (ok) {
          val syncedStrip = ensureAllOutletsState(merged.stripStatus, turnOn)
          merged.copy(hubOnline = true, stripStatus = syncedStrip, lastError = "")
        } else {
          merged
        }
      } else {
        if (prefs.espHost.isBlank()) {
          return@runAndSync initialSnapshot.copy(hubOnline = false, lastError = "No IP")
        }
        val cmdRes = repo.setStripOutlet(0, nextAction)
        if (cmdRes.isSuccess) {
          delay(220L)
          val freshStrip = repo.getStripStatus().getOrNull()
          val nextStrip =
            freshStrip ?: ensureAllOutletsState(initialSnapshot.stripStatus, turnOn)
          initialSnapshot.copy(
            hubOnline = true,
            stripStatus = nextStrip,
            lastError = "",
          )
        } else {
          handleLocalFailure(initialSnapshot, cmdRes.exceptionOrNull())
        }
      }
    }
  }

  private suspend fun runAndSync(
    context: Context,
    block: suspend (
      prefs: UserPreferences,
      stripCfg: com.example.data.model.StripFeatureConfig,
      snapshot: WidgetSnapshot,
      repo: VoiceHubRepository,
      mqtt: MqttClientManager,
    ) -> WidgetSnapshot,
  ) = withContext(Dispatchers.IO) {
    actionMutex.withLock {
      val appCtx = context.applicationContext
      val prefsRepo = PreferencesRepository(appCtx)
      val featureStore = StripFeatureStore(appCtx)
      val store = WidgetSnapshotStore(appCtx)
      val prefs = prefsRepo.preferencesFlow.first()
      val stripCfg = featureStore.configFlow.first()
      val snapshot = store.read()
      val repo =
        VoiceHubRepository(fastWidgetMode = true).apply {
          if (prefs.espHost.isNotBlank()) updateBaseUrl(prefs.espHost)
        }
      val mqtt = MqttClientManager()

      val result =
        withTimeoutOrNull(10_500L) {
          block(prefs, stripCfg, snapshot, repo, mqtt)
        } ?: snapshot.copy(hubOnline = false, lastError = "Timeout")

      val finalized = result.copy(isBusy = false, lastUpdatedMs = System.currentTimeMillis())
      store.save(finalized)
      VoiceHubWidgetUpdater.updateAll(appCtx)
    }
  }

  private suspend fun fetchStripSnapshot(
    prefs: UserPreferences,
    existing: WidgetSnapshot,
    repo: VoiceHubRepository,
    mqtt: MqttClientManager,
  ): WidgetSnapshot {
    if (prefs.connectionMode == ConnectionMode.REMOTE) {
      val mqttCfg = prefs.toMqttConfig()
      if (!mqttCfg.isValid) {
        return existing.copy(hubOnline = false, isBusy = false, lastError = "No MQTT")
      }
      val res =
        mqtt.executeOneShot(
          config = mqttCfg,
          subscribeSubTopics = stripSubscribeTopics,
          waitAfterPublishMs = 1_200L,
        )
      return mergeMqttStripSnapshot(existing, res)
    }

    if (prefs.espHost.isBlank()) {
      return existing.copy(hubOnline = false, isBusy = false, lastError = "No IP")
    }

    val stripRes = repo.getStripStatus()
    val strip = stripRes.getOrNull()
    return if (stripRes.isSuccess && strip != null) {
      existing.copy(
        hubOnline = true,
        stripStatus = strip,
        isBusy = false,
        lastError = "",
      )
    } else {
      handleLocalFailure(existing, stripRes.exceptionOrNull())
    }
  }

  private fun handleLocalFailure(existing: WidgetSnapshot, err: Throwable?): WidgetSnapshot {
    if (err is HttpStatusException && err.code == 409) {
      return existing.copy(
        hubOnline = true,
        stripStatus = (existing.stripStatus ?: StripStatus()).copy(on = false),
        isBusy = false,
        lastError = "Unpaired",
      )
    }
    return existing.copy(
      hubOnline = false,
      isBusy = false,
      lastError = "Offline",
    )
  }

  private fun mergeMqttStripSnapshot(
    existing: WidgetSnapshot,
    res: Result<MqttSnapshot>,
  ): WidgetSnapshot {
    val mqttSnap = res.getOrNull()
    if (res.isFailure || mqttSnap == null || !mqttSnap.brokerConnected) {
      return existing.copy(
        hubOnline = false,
        isBusy = false,
        lastError = "MQTT offline",
      )
    }
    return existing.copy(
      hubOnline = mqttSnap.hubOnline,
      stripStatus = mqttSnap.stripStatus ?: existing.stripStatus,
      isBusy = false,
      lastError = mqttSnap.lastError.orEmpty(),
    )
  }

  private fun ensureOutletState(
    strip: StripStatus?,
    outletIndex: Int,
    wantOn: Boolean,
  ): StripStatus {
    val base = strip ?: StripStatus(on = true, o = List(4) { StripOutlet() })
    val padded = List(4) { idx -> base.o.getOrElse(idx) { StripOutlet() } }
    val updatedOutlets =
      padded.mapIndexed { idx, o ->
        if (idx == outletIndex) o.copy(on = if (wantOn) 1 else 0) else o
      }
    return base.copy(on = true, o = updatedOutlets)
  }

  private fun ensureAllOutletsState(
    strip: StripStatus?,
    wantOn: Boolean,
  ): StripStatus {
    val base = strip ?: StripStatus(on = true, o = List(4) { StripOutlet() })
    val padded = List(4) { idx -> base.o.getOrElse(idx) { StripOutlet() } }
    val updatedOutlets = padded.map { it.copy(on = if (wantOn) 1 else 0) }
    return base.copy(on = true, o = updatedOutlets)
  }
}

class RefreshWidgetAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    VoiceHubWidgetController.refresh(context)
  }
}

class ToggleOutletWidgetAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    val idx = parameters[KEY_OUTLET_INDEX] ?: return
    VoiceHubWidgetController.toggleOutlet(context, idx)
  }

  companion object {
    val KEY_OUTLET_INDEX = ActionParameters.Key<Int>("outlet_index")
  }
}

class StripAllWidgetAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    val turnOn = parameters[KEY_TURN_ON] ?: false
    VoiceHubWidgetController.stripAll(context, turnOn)
  }

  companion object {
    val KEY_TURN_ON = ActionParameters.Key<Boolean>("turn_on")
  }
}
