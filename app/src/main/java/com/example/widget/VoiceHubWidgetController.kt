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
import com.example.data.model.ControlDeviceKey
import com.example.data.model.ControlSlot
import com.example.data.model.ControlSlotResolver
import com.example.data.model.DeviceStateInference
import com.example.data.model.DeviceStateSource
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
    runCatching { VoiceHubControlWidget().updateAll(context) }
  }
}

object VoiceHubWidgetController {

  private val actionMutex = Mutex()
  private val stripSubscribeTopics = listOf("status", "state/strip", "result")
  private val controlSubscribeTopics = listOf("status", "state/strip", "state/r1", "state/r2", "commands", "result")

  private fun UserPreferences.toMqttConfig(): MqttConfig =
    MqttConfig(
      host = mqttHost,
      port = mqttPort,
      username = mqttUser,
      password = mqttPass,
      prefix = mqttPrefix,
    )

  suspend fun refresh(context: Context) {
    runAndSync(context) { prefs, stripCfg, snapshot, repo, mqtt, _ ->
      val updatedStrip =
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
          fetchFullWidgetSnapshot(prefs, snapshot, repo, mqtt)
        }
      updatedStrip
    }
  }

  suspend fun refreshControl(context: Context) {
    runAndSync(context) { prefs, _, snapshot, repo, mqtt, _ ->
      fetchFullWidgetSnapshot(prefs, snapshot, repo, mqtt)
    }
  }

  suspend fun toggleOutlet(context: Context, outletIndex: Int) {
    if (outletIndex !in 0..3) return
    runAndSync(context) { prefs, stripCfg, initialSnapshot, repo, mqtt, _ ->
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

  suspend fun stripAll(context: Context, turnOn: Boolean): WidgetSnapshot {
    return runAndSync(context) { prefs, stripCfg, initialSnapshot, repo, mqtt, _ ->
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

  suspend fun toggleDevice(context: Context, deviceKey: String): WidgetSnapshot {
    val dev = ControlDeviceKey.entries.firstOrNull { it.key == deviceKey }
      ?: return WidgetSnapshotStore(context.applicationContext).read()

    return runAndSync(context) { prefs, _, snapshot, repo, mqtt, prefsRepo ->
      val cmds =
        if (snapshot.commands.isNotEmpty() || prefs.connectionMode == ConnectionMode.REMOTE) snapshot.commands
        else repo.getCommands().getOrNull().orEmpty()
      val resolved = ControlSlotResolver.resolve(cmds, prefs.pinnedSlots)
      val relayMap =
        DeviceStateInference.resolveRelayMapping(
          mode = prefs.relayMappingMode,
          commands = cmds,
          resolvedSlots = resolved,
          cachedRelays = prefs.detectedDeviceRelays,
        )
      val onId = resolved[dev.onSlot]
      val offId = resolved[dev.offSlot]
      val relayNum = relayMap[dev]
      val curOn =
        snapshot.deviceStateFor(dev)?.isOn
          ?: (relayNum?.let { if (it == 1) snapshot.relay1On else snapshot.relay2On })
          ?: (prefs.trackedDeviceStates[dev.key] == true)
      val nextOn = !curOn

      if (prefs.connectionMode == ConnectionMode.REMOTE) {
        val mqttCfg = prefs.toMqttConfig()
        if (!mqttCfg.isValid) {
          return@runAndSync snapshot.copy(hubOnline = false, lastError = "No MQTT")
        }
        val publishPair =
          when {
            onId != null -> {
              val targetId = if (offId != null) (if (nextOn) onId else offId) else onId
              "cmd/run" to targetId.toString()
            }
            relayNum != null -> "cmd/relay" to "$relayNum:${if (nextOn) "on" else "off"}"
            else -> return@runAndSync snapshot.copy(lastError = "Unbound")
          }
        val res =
          mqtt.executeOneShot(
            config = mqttCfg,
            publishSubTopic = publishPair.first,
            publishPayload = publishPair.second,
            subscribeSubTopics = controlSubscribeTopics,
            waitAfterPublishMs = 1_500L,
          )
        val snap = res.getOrNull()
        if (res.isSuccess && snap != null && snap.brokerConnected && snap.lastError == null) {
          prefsRepo.setTrackedDeviceState(dev.key, nextOn)
          updateDeviceSnapshot(
            base = mergeMqttFullSnapshot(snapshot, snap),
            dev = dev,
            isOn = nextOn,
            relayNum = relayNum,
          ).copy(hubOnline = true, lastError = "")
        } else {
          snapshot.copy(hubOnline = false, lastError = "MQTT offline")
        }
      } else {
        if (prefs.espHost.isBlank()) {
          return@runAndSync snapshot.copy(hubOnline = false, lastError = "No IP")
        }
        val success =
          when {
            onId != null -> {
              val targetId = if (offId != null) (if (nextOn) onId else offId) else onId
              repo.runCommand(targetId).isSuccess
            }
            relayNum != null -> repo.setRelay(relayNum, if (nextOn) "on" else "off").isSuccess
            else -> false
          }
        if (success) {
          prefsRepo.setTrackedDeviceState(dev.key, nextOn)
          val updatedRelays = repo.getRelayStatus().getOrNull()
          val updatedBase =
            snapshot.copy(
              hubOnline = true,
              commands = cmds.ifEmpty { snapshot.commands },
              relay1On = updatedRelays?.let { it.r1 != 0 } ?: snapshot.relay1On,
              relay2On = updatedRelays?.let { it.r2 != 0 } ?: snapshot.relay2On,
              lastError = "",
            )
          updateDeviceSnapshot(updatedBase, dev, nextOn, relayNum)
        } else {
          snapshot.copy(
            lastError = if (onId == null && relayNum == null) "Unbound" else "Offline",
            hubOnline = onId == null && relayNum == null && snapshot.hubOnline,
          )
        }
      }
    }
  }

  suspend fun toggleClap(context: Context): WidgetSnapshot {
    return runAndSync(context) { prefs, _, snapshot, repo, _, _ ->
      if (prefs.connectionMode == ConnectionMode.REMOTE) {
        return@runAndSync snapshot.copy(lastError = "Local only")
      }
      if (prefs.espHost.isBlank()) {
        return@runAndSync snapshot.copy(hubOnline = false, lastError = "No IP")
      }
      val curOn = snapshot.clapOn ?: (repo.getClapStatus().getOrNull()?.isEnabled == true)
      val nextOn = !curOn
      val res = repo.setClapEnabled(nextOn)
      if (res.isSuccess) {
        snapshot.copy(hubOnline = true, clapOn = nextOn, lastError = "")
      } else {
        snapshot.copy(hubOnline = false, lastError = "Offline")
      }
    }
  }

  suspend fun everythingOff(context: Context): WidgetSnapshot {
    return runAndSync(context) { prefs, stripCfg, snapshot, repo, mqtt, prefsRepo ->
      val cmds =
        if (snapshot.commands.isNotEmpty() || prefs.connectionMode == ConnectionMode.REMOTE) snapshot.commands
        else repo.getCommands().getOrNull().orEmpty()
      val resolved = ControlSlotResolver.resolve(cmds, prefs.pinnedSlots)

      val excludedHubIdx = DeviceStateInference.resolveProtectedHubOutletIndex(stripCfg)

      if (prefs.connectionMode == ConnectionMode.REMOTE) {
        val mqttCfg = prefs.toMqttConfig()
        if (!mqttCfg.isValid) {
          return@runAndSync snapshot.copy(hubOnline = false, lastError = "No MQTT")
        }
        val toRunIds = buildList {
          resolved[ControlSlot.TV_OFF]?.let(::add)
          resolved[ControlSlot.AC_OFF]?.let(::add)
          (resolved[ControlSlot.PC_OFF] ?: resolved[ControlSlot.PC_SLEEP])?.let(::add)
        }
        var anyOk = false
        toRunIds.forEach { cmdId ->
          val r = mqtt.executeOneShot(mqttCfg, "cmd/run", cmdId.toString(), waitAfterPublishMs = 350L)
          if (r.isSuccess && r.getOrNull()?.brokerConnected == true) anyOk = true
          delay(120L)
        }
        if (excludedHubIdx !in 0..3) {
          if (stripCfg.connectionMode == StripConnectionMode.DIRECT_LAN && DirectStripServer.state.value.isConnected) {
            if (DirectStripServer.sendOnoff(0, "off").isSuccess) anyOk = true
          } else {
            if (mqtt.executeOneShot(mqttCfg, "cmd/strip", "0:off", waitAfterPublishMs = 350L).isSuccess) anyOk = true
          }
        } else {
          for (idx in 0..3) {
            if (idx == excludedHubIdx) continue
            val outletNum = idx + 1
            if (stripCfg.connectionMode == StripConnectionMode.DIRECT_LAN && DirectStripServer.state.value.isConnected) {
              if (DirectStripServer.sendOnoff(outletNum, "off").isSuccess) anyOk = true
            } else {
              if (mqtt.executeOneShot(mqttCfg, "cmd/strip", "$outletNum:off", waitAfterPublishMs = 200L).isSuccess) anyOk = true
            }
            delay(80L)
          }
        }
        if (mqtt.executeOneShot(mqttCfg, "cmd/relay", "1:off", waitAfterPublishMs = 300L).isSuccess) anyOk = true
        delay(80L)
        if (mqtt.executeOneShot(mqttCfg, "cmd/relay", "2:off", waitAfterPublishMs = 300L).isSuccess) anyOk = true

        ControlDeviceKey.entries.forEach { prefsRepo.setTrackedDeviceState(it.key, false) }
        val clearedDevices = snapshot.devices.map { it.copy(isOn = false) }
        snapshot.copy(
          hubOnline = anyOk || snapshot.hubOnline,
          stripStatus = ensureOutletsOffExcept(snapshot.stripStatus, excludedHubIdx),
          relay1On = false,
          relay2On = false,
          devices = clearedDevices,
          lastError = if (anyOk) "" else "MQTT offline",
        )
      } else {
        if (prefs.espHost.isBlank() && stripCfg.connectionMode != StripConnectionMode.DIRECT_LAN) {
          return@runAndSync snapshot.copy(hubOnline = false, lastError = "No IP")
        }
        var anyOk = false
        if (prefs.espHost.isNotBlank()) {
          listOfNotNull(
            resolved[ControlSlot.TV_OFF],
            resolved[ControlSlot.AC_OFF],
            resolved[ControlSlot.PC_OFF] ?: resolved[ControlSlot.PC_SLEEP],
          ).forEach { cmdId ->
            if (repo.runCommand(cmdId).isSuccess) anyOk = true
            delay(160L)
          }
          if (repo.setRelay(1, "off").isSuccess) anyOk = true
          delay(80L)
          if (repo.setRelay(2, "off").isSuccess) anyOk = true
        }
        if (excludedHubIdx !in 0..3) {
          if (stripCfg.connectionMode == StripConnectionMode.DIRECT_LAN && DirectStripServer.state.value.isConnected) {
            if (DirectStripServer.sendOnoff(0, "off").isSuccess) anyOk = true
          } else if (prefs.espHost.isNotBlank()) {
            if (repo.setStripOutlet(0, "off").isSuccess) anyOk = true
          }
        } else {
          for (idx in 0..3) {
            if (idx == excludedHubIdx) continue
            val outletNum = idx + 1
            if (stripCfg.connectionMode == StripConnectionMode.DIRECT_LAN && DirectStripServer.state.value.isConnected) {
              if (DirectStripServer.sendOnoff(outletNum, "off").isSuccess) anyOk = true
            } else if (prefs.espHost.isNotBlank()) {
              if (repo.setStripOutlet(outletNum, "off").isSuccess) anyOk = true
            }
            delay(80L)
          }
        }
        ControlDeviceKey.entries.forEach { prefsRepo.setTrackedDeviceState(it.key, false) }
        val clearedDevices = snapshot.devices.map { it.copy(isOn = false) }
        snapshot.copy(
          hubOnline = anyOk,
          stripStatus = ensureOutletsOffExcept(snapshot.stripStatus, excludedHubIdx),
          relay1On = false,
          relay2On = false,
          devices = clearedDevices,
          lastError = if (anyOk) "" else "Offline",
        )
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
      prefsRepo: PreferencesRepository,
    ) -> WidgetSnapshot,
  ): WidgetSnapshot = withContext(Dispatchers.IO) {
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
        withTimeoutOrNull(11_000L) {
          block(prefs, stripCfg, snapshot, repo, mqtt, prefsRepo)
        } ?: snapshot.copy(hubOnline = false, lastError = "Timeout")

      val finalized = result.copy(isBusy = false, lastUpdatedMs = System.currentTimeMillis())
      store.save(finalized)
      VoiceHubWidgetUpdater.updateAll(appCtx)
      finalized
    }
  }

  private suspend fun fetchFullWidgetSnapshot(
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
          subscribeSubTopics = controlSubscribeTopics,
          waitAfterPublishMs = 1_300L,
        )
      val snap = res.getOrNull()
      return if (res.isSuccess && snap != null && snap.brokerConnected) {
        mergeMqttFullSnapshot(existing, snap)
      } else {
        existing.copy(hubOnline = false, isBusy = false, lastError = "MQTT offline")
      }
    }

    if (prefs.espHost.isBlank()) {
      return existing.copy(hubOnline = false, isBusy = false, lastError = "No IP")
    }

    val stripRes = repo.getStripStatus()
    val relayRes = repo.getRelayStatus()
    val clapRes = repo.getClapStatus()
    val cmdRes = if (existing.commands.isEmpty()) repo.getCommands() else null

    val strip = stripRes.getOrNull()
    val relays = relayRes.getOrNull()
    val clap = clapRes.getOrNull()
    val cmds = cmdRes?.getOrNull() ?: existing.commands

    val anyOk = stripRes.isSuccess || relayRes.isSuccess || clapRes.isSuccess
    return if (anyOk) {
      val nextR1 = relays?.let { it.r1 != 0 } ?: existing.relay1On
      val nextR2 = relays?.let { it.r2 != 0 } ?: existing.relay2On
      var base =
        existing.copy(
          hubOnline = true,
          commands = cmds,
          stripStatus = strip ?: existing.stripStatus,
          relay1On = nextR1,
          relay2On = nextR2,
          clapOn = clap?.isEnabled ?: existing.clapOn,
          isBusy = false,
          lastError = "",
        )
      val resolved = ControlSlotResolver.resolve(cmds, prefs.pinnedSlots)
      val relayMap =
        DeviceStateInference.resolveRelayMapping(
          mode = prefs.relayMappingMode,
          commands = cmds,
          resolvedSlots = resolved,
          cachedRelays = prefs.detectedDeviceRelays,
        )
      relayMap.forEach { (dev, rNum) ->
        val rOn = if (rNum == 1) nextR1 else nextR2
        if (rOn != null) {
          base = updateDeviceSnapshot(base, dev, rOn, rNum)
        }
      }
      base
    } else {
      handleLocalFailure(existing, stripRes.exceptionOrNull() ?: relayRes.exceptionOrNull())
    }
  }

  private fun mergeMqttFullSnapshot(existing: WidgetSnapshot, snap: MqttSnapshot): WidgetSnapshot {
    val nextR1 = snap.relay1On ?: existing.relay1On
    val nextR2 = snap.relay2On ?: existing.relay2On
    val cmds = if (snap.commands.isNotEmpty()) snap.commands else existing.commands
    return existing.copy(
      hubOnline = snap.hubOnline,
      commands = cmds,
      stripStatus = snap.stripStatus ?: existing.stripStatus,
      relay1On = nextR1,
      relay2On = nextR2,
      isBusy = false,
      lastError = snap.lastError.orEmpty(),
    )
  }

  private fun updateDeviceSnapshot(
    base: WidgetSnapshot,
    dev: ControlDeviceKey,
    isOn: Boolean,
    relayNum: Int?,
  ): WidgetSnapshot {
    val updatedList = base.devices.filterNot { it.key == dev.key } +
      WidgetDeviceSnapshot(
        key = dev.key,
        isOn = isOn,
        source = if (relayNum != null) DeviceStateSource.RELAY.name else DeviceStateSource.MANUAL.name,
        relayNumber = relayNum,
      )
    val r1 = if (relayNum == 1) isOn else base.relay1On
    val r2 = if (relayNum == 2) isOn else base.relay2On
    return base.copy(devices = updatedList, relay1On = r1, relay2On = r2)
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

  private fun ensureOutletsOffExcept(
    strip: StripStatus?,
    excludedIndex: Int,
  ): StripStatus {
    val base = strip ?: StripStatus(on = true, o = List(4) { StripOutlet() })
    val padded = List(4) { idx -> base.o.getOrElse(idx) { StripOutlet() } }
    val updatedOutlets =
      padded.mapIndexed { idx, outlet ->
        if (idx == excludedIndex) outlet else outlet.copy(on = 0)
      }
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

class ToggleDeviceWidgetAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    val key = parameters[KEY_DEVICE_KEY] ?: return
    VoiceHubWidgetController.toggleDevice(context, key)
  }

  companion object {
    val KEY_DEVICE_KEY = ActionParameters.Key<String>("device_key")
  }
}

class ToggleClapWidgetAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    VoiceHubWidgetController.toggleClap(context)
  }
}

class EverythingOffWidgetAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    VoiceHubWidgetController.everythingOff(context)
  }
}
