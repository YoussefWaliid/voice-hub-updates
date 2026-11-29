package com.example.tiles

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.data.local.PreferencesRepository
import com.example.data.model.ConnectionMode
import com.example.data.remote.VoiceHubRepository
import com.example.widget.VoiceHubWidgetController
import com.example.widget.WidgetSnapshotStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

abstract class BaseVoiceHubTileService : TileService() {
  protected val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  override fun onDestroy() {
    tileScope.cancel()
    super.onDestroy()
  }

  protected fun setTileSubtitle(text: String) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      qsTile?.subtitle = text
    }
  }
}

class EverythingOffTileService : BaseVoiceHubTileService() {

  override fun onStartListening() {
    super.onStartListening()
    qsTile?.apply {
      state = Tile.STATE_INACTIVE
      setTileSubtitle("Tap to turn all off")
      updateTile()
    }
  }

  override fun onClick() {
    super.onClick()
    val tile = qsTile ?: return
    tile.state = Tile.STATE_ACTIVE
    setTileSubtitle("Turning off...")
    tile.updateTile()

    tileScope.launch {
      val result = VoiceHubWidgetController.everythingOff(applicationContext)
      val ok = result.lastError.isBlank()
      setTileSubtitle(if (ok) "All turned off" else result.lastError)
      tile.state = Tile.STATE_ACTIVE
      tile.updateTile()
      delay(1_200L)
      tile.state = Tile.STATE_INACTIVE
      setTileSubtitle("Tap to turn all off")
      tile.updateTile()
    }
  }
}

class ClapControlTileService : BaseVoiceHubTileService() {

  override fun onStartListening() {
    super.onStartListening()
    tileScope.launch {
      val appCtx = applicationContext
      val prefs = PreferencesRepository(appCtx).preferencesFlow.first()
      val store = WidgetSnapshotStore(appCtx)
      val snap = store.read()
      val tile = qsTile ?: return@launch

      if (prefs.connectionMode == ConnectionMode.REMOTE) {
        tile.state = Tile.STATE_UNAVAILABLE
        setTileSubtitle("Local Wi-Fi only")
        tile.updateTile()
        return@launch
      }
      if (prefs.espHost.isBlank()) {
        tile.state = Tile.STATE_UNAVAILABLE
        setTileSubtitle("Set ESP32 IP")
        tile.updateTile()
        return@launch
      }

      var clapEnabled = snap.clapOn
      val repo = VoiceHubRepository(fastWidgetMode = true).apply { updateBaseUrl(prefs.espHost) }
      val live = repo.getClapStatus().getOrNull()
      if (live != null) {
        clapEnabled = live.isEnabled
        store.save(snap.copy(hubOnline = true, clapOn = clapEnabled))
      }

      tile.state = if (clapEnabled == true) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
      setTileSubtitle(if (clapEnabled == true) "Listening" else "Off")
      tile.updateTile()
    }
  }

  override fun onClick() {
    super.onClick()
    tileScope.launch {
      val updated = VoiceHubWidgetController.toggleClap(applicationContext)
      val tile = qsTile ?: return@launch
      if (updated.lastError == "Local only") {
        tile.state = Tile.STATE_UNAVAILABLE
        setTileSubtitle("Local Wi-Fi only")
      } else if (updated.lastError.isNotBlank()) {
        tile.state = Tile.STATE_INACTIVE
        setTileSubtitle(updated.lastError)
      } else {
        val active = updated.clapOn == true
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        setTileSubtitle(if (active) "Listening" else "Off")
      }
      tile.updateTile()
    }
  }
}

class StripMasterTileService : BaseVoiceHubTileService() {

  override fun onStartListening() {
    super.onStartListening()
    tileScope.launch {
      val snap = WidgetSnapshotStore(applicationContext).read()
      applyStripTileState(snap.stripStatus, snap.lastError)
    }
  }

  override fun onClick() {
    super.onClick()
    tileScope.launch {
      val currentSnap = WidgetSnapshotStore(applicationContext).read()
      val anyOn = currentSnap.stripStatus?.on == true && currentSnap.stripStatus.o.any { it.isOn }
      val updated = VoiceHubWidgetController.stripAll(applicationContext, turnOn = !anyOn)
      applyStripTileState(updated.stripStatus, updated.lastError)
    }
  }

  private fun applyStripTileState(strip: com.example.data.model.StripStatus?, error: String) {
    val tile = qsTile ?: return
    val isLive = strip?.on == true
    val activeCount = if (isLive) strip!!.o.count { it.isOn } else 0
    val watts = if (isLive) strip!!.o.sumOf { it.w.toDouble() } else 0.0
    tile.state =
      when {
        !isLive && error.isNotBlank() -> Tile.STATE_INACTIVE
        activeCount > 0 -> Tile.STATE_ACTIVE
        else -> Tile.STATE_INACTIVE
      }
    val sub =
      when {
        !isLive && error.isNotBlank() -> error
        !isLive -> "Offline"
        watts >= 1.0 -> "$activeCount/4 ON · ${watts.toInt()}W"
        else -> "$activeCount/4 ON"
      }
    setTileSubtitle(sub)
    tile.updateTile()
  }
}
