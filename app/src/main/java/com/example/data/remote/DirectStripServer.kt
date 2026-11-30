package com.example.data.remote

import com.example.data.model.DirectStripServerState
import com.example.data.model.StripOutlet
import com.example.data.model.StripStatus
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * In-app MTTL-W01 direct LAN TCP controller listening on port 10086.
 * Allows Voice Hub to control the power strip directly over local Wi-Fi even if the ESP32 Hub is powered off.
 */
object DirectStripServer {

  const val STRIP_PORT = 10086
  private const val POLL_INTERVAL_MS = 2_000L
  private const val DEAD_TIMEOUT_MS = 45_000L
  private const val PENDING_TIMEOUT_MS = 10_000L

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  private val _state = MutableStateFlow(DirectStripServerState())
  val state: StateFlow<DirectStripServerState> = _state.asStateFlow()

  private val lock = Any()
  private var serverJob: Job? = null
  private var serverSocket: ServerSocket? = null
  private var activeSocket: Socket? = null
  private var activeOut: OutputStream? = null
  private var activeReaderJob: Job? = null
  private var activePollerJob: Job? = null
  private var activeLastRxMs: Long = 0L
  private var activeVolt: Float = 0f
  private var activeVoltAtMs: Long = 0L
  private var activeOutlets: MutableList<StripOutlet> = MutableList(4) { StripOutlet() }
  private var activeMac: String = ""
  private var activeFw: String = ""
  private var activeModel: String = ""
  private var connectedSinceMs: Long = 0L
  private var lastTelemetryMs: Long = 0L
  private var rawFrame: String = ""

  private var lastClientIp: String = ""
  private var lastRxNote: String = ""

  fun start() {
    synchronized(lock) {
      if (serverJob?.isActive == true && serverSocket?.isClosed == false) {
        scope.launch { refreshLocalIp() }
        return
      }
      serverJob?.cancel()
      serverJob =
        scope.launch {
          val ip = resolveLocalWifiIpv4()
          _state.update { it.copy(phoneIp = ip, lastError = "") }
          runAcceptLoop()
        }
    }
  }

  fun stop() {
    synchronized(lock) {
      serverJob?.cancel()
      serverJob = null
      runCatching { serverSocket?.close() }
      serverSocket = null
      dropActiveLocked("stopped", resolveIp = false)
      _state.update {
        DirectStripServerState(
          phoneIp = it.phoneIp,
          isListening = false,
          lastClientIp = lastClientIp,
          lastRxNote = lastRxNote,
        )
      }
    }
    scope.launch { refreshLocalIp() }
  }

  fun restart() {
    scope.launch {
      val oldJob: Job?
      synchronized(lock) {
        oldJob = serverJob
        serverJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        dropActiveLocked("stopped")
      }
      runCatching {
        oldJob?.cancel()
        oldJob?.join()
      }
      start()
    }
  }

  fun refreshLocalIp() {
    val ip = resolveLocalWifiIpv4()
    _state.update { current ->
      val updatedStatus = current.stripStatus?.copy(ip = ip)
      current.copy(phoneIp = ip, stripStatus = updatedStatus)
    }
  }

  private suspend fun runAcceptLoop() {
    while (scope.isActive) {
      var ss: ServerSocket? = null
      try {
        ss =
          ServerSocket().apply {
            reuseAddress = true
            soTimeout = 1_500
            bind(InetSocketAddress(STRIP_PORT))
          }
        synchronized(lock) { serverSocket = ss }
        val localIp = resolveLocalWifiIpv4()
        _state.update {
          it.copy(
            isListening = true,
            phoneIp = localIp,
            port = STRIP_PORT,
            lastError = "",
            lastClientIp = lastClientIp,
            lastRxNote = lastRxNote,
            stripStatus =
              it.stripStatus?.copy(ip = localIp, port = STRIP_PORT)
                ?: StripStatus(ip = localIp, port = STRIP_PORT, on = false),
          )
        }

        while (scope.isActive && !ss.isClosed) {
          val incoming =
            try {
              ss.accept()
            } catch (_: SocketTimeoutException) {
              refreshLocalIp()
              continue
            }
          scope.launch { handlePendingClient(incoming) }
        }
      } catch (e: Throwable) {
        if (!scope.isActive) break
        val localIp = resolveLocalWifiIpv4()
        _state.update {
          it.copy(
            isListening = false,
            phoneIp = localIp,
            lastError = e.message ?: "Port $STRIP_PORT busy",
            lastClientIp = lastClientIp,
            lastRxNote = lastRxNote,
          )
        }
        delay(1_200L)
      } finally {
        runCatching { ss?.close() }
        synchronized(lock) {
          if (serverSocket === ss) serverSocket = null
        }
      }
    }
  }

  private suspend fun handlePendingClient(client: Socket) {
    val peerIp = client.inetAddress?.hostAddress.orEmpty()
    synchronized(lock) {
      lastClientIp = peerIp
      lastRxNote = "TCP connected from $peerIp"
      _state.update { it.copy(lastClientIp = lastClientIp, lastRxNote = lastRxNote) }
    }
    try {
      client.tcpNoDelay = true
      client.soTimeout = 350
      val input = BufferedInputStream(client.getInputStream(), 2048)
      val out = client.getOutputStream()
      val lineBuf = StringBuilder(256)
      val startMs = System.currentTimeMillis()
      val deadline = startMs + PENDING_TIMEOUT_MS
      var probed = false

      var bootInfo: MttlBootInfo? = null
      var initialDeferredLine: String? = null
      while (System.currentTimeMillis() < deadline && !client.isClosed && scope.isActive) {
        val now = System.currentTimeMillis()
        if (!probed && now - startMs >= 1_100L) {
          probed = true
          runCatching {
            out.write("up:power_report:1:vol\r\nup:getinfo:all\r\n".toByteArray(Charsets.UTF_8))
            out.flush()
          }
        }
        val ch =
          try {
            input.read()
          } catch (_: SocketTimeoutException) {
            continue
          }
        if (ch < 0) break
        if (ch == 0 || ch == '\r'.code) continue
        if (ch != '\n'.code) {
          if (lineBuf.length < 2048) lineBuf.append(ch.toChar()) else lineBuf.clear()
          continue
        }
        val line = lineBuf.toString().trim()
        lineBuf.clear()
        if (line.isEmpty()) continue
        synchronized(lock) {
          lastRxNote = line.take(90)
          _state.update { it.copy(lastRxNote = lastRxNote) }
        }
        val parsed =
          MttlProtocolParser.parseBootInfo(line)
            ?: MttlProtocolParser.parseFlexibleBootInfo(line)
        if (parsed != null) {
          bootInfo = parsed
          break
        }
        val normalized = MttlProtocolParser.normalizeEventPrefix(line)
        if (line.startsWith("up:getinfo:") ||
          normalized.startsWith("up:power_report:") ||
          normalized.startsWith("up:onoff:")
        ) {
          bootInfo = MttlBootInfo(model = "MTTL-W01", mac = "", fw = "")
          initialDeferredLine = line
          break
        }
      }

      if (bootInfo == null) {
        runCatching { client.close() }
        return
      }

      promoteClient(client, input, bootInfo)
      if (initialDeferredLine != null) {
        handleLineFromActive(client, initialDeferredLine)
      }
    } catch (_: Throwable) {
      runCatching { client.close() }
    }
  }

  private fun promoteClient(client: Socket, input: BufferedInputStream, boot: MttlBootInfo) {
    synchronized(lock) {
      dropActiveLocked("replaced")
      val now = System.currentTimeMillis()
      activeSocket = client
      activeOut = client.getOutputStream()
      activeModel = boot.model
      activeMac = boot.mac
      activeFw = boot.fw
      activeLastRxMs = now
      connectedSinceMs = now
      activeOutlets = MutableList(4) { StripOutlet() }
      lastTelemetryMs = 0L
      rawFrame = ""
      client.soTimeout = 1_500

      activeReaderJob = scope.launch { runClientReaderLoop(client, input) }
      activePollerJob = scope.launch { runClientPollerLoop(client) }
      publishSnapshotLocked()
    }
    scope.launch { requestRefreshNow() }
  }

  private suspend fun runClientReaderLoop(client: Socket, input: BufferedInputStream) {
    val lineBuf = StringBuilder(512)
    try {
      while (scope.isActive && !client.isClosed) {
        val ch =
          try {
            input.read()
          } catch (_: SocketTimeoutException) {
            synchronized(lock) {
              if (activeSocket === client && System.currentTimeMillis() - activeLastRxMs > DEAD_TIMEOUT_MS) {
                dropActiveLocked("timeout")
              }
            }
            continue
          }
        if (ch < 0) break
        if (ch == 0 || ch == '\r'.code) continue
        if (ch != '\n'.code) {
          if (lineBuf.length < 2048) lineBuf.append(ch.toChar()) else lineBuf.clear()
          continue
        }
        val rawLine = lineBuf.toString().trim()
        lineBuf.clear()
        if (rawLine.isEmpty()) continue
        handleLineFromActive(client, rawLine)
      }
    } catch (_: Throwable) {
      // Closed
    } finally {
      synchronized(lock) {
        if (activeSocket === client) {
          dropActiveLocked("socket closed")
        }
      }
    }
  }

  private suspend fun runClientPollerLoop(client: Socket) {
    while (scope.isActive) {
      delay(POLL_INTERVAL_MS)
      val stillSame = synchronized(lock) { activeSocket === client && !client.isClosed }
      if (!stillSame) break
      sendLinesToSocket(client, listOf("up:power_report:1:vol", "up:getinfo:all"))
      synchronized(lock) {
        if (activeSocket === client) publishSnapshotLocked()
      }
    }
  }

  private fun handleLineFromActive(client: Socket, rawLine: String) {
    val now = System.currentTimeMillis()
    synchronized(lock) {
      if (activeSocket !== client) return
      activeLastRxMs = now

      if (rawLine.startsWith("up:getinfo:")) {
        val frame = MttlProtocolParser.parseGetInfoBody(rawLine.removePrefix("up:getinfo:"))
        if (frame != null) {
          activeOutlets = frame.outlets.toMutableList()
          rawFrame = frame.rawBody
          lastTelemetryMs = now
          publishSnapshotLocked()
        }
        return
      }

      val normalized = MttlProtocolParser.normalizeEventPrefix(rawLine)
      if (normalized.startsWith("up:power_report:")) {
        MttlProtocolParser.parseVoltLine(normalized)?.let { v ->
          activeVolt = v
          activeVoltAtMs = now
          publishSnapshotLocked()
        }
        return
      }

      if (normalized.startsWith("up:onoff:")) {
        MttlProtocolParser.parseOnoffEcho(normalized)?.let { (ch, isOn) ->
          val cur = activeOutlets[ch - 1]
          activeOutlets[ch - 1] = cur.copy(on = if (isOn) 1 else 0)
          publishSnapshotLocked()
        }
      }
    }
  }

  suspend fun sendOnoff(outletNumber: Int, action: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanAction = action.trim().lowercase(Locale.US)
        require(outletNumber in 0..4) { "Invalid outlet number: $outletNumber" }

        val targetSocket: Socket
        val wantOn: Boolean
        synchronized(lock) {
          targetSocket =
            activeSocket?.takeIf { !it.isClosed && it.isConnected }
              ?: throw IllegalStateException("Power strip not connected directly")
          wantOn =
            when (cleanAction) {
              "on", "1" -> true
              "off", "0" -> false
              "toggle" ->
                if (outletNumber == 0) !activeOutlets.any { it.isOn }
                else !activeOutlets[outletNumber - 1].isOn
              else -> throw IllegalArgumentException("Invalid action: $action")
            }
          if (outletNumber == 0) {
            for (i in 0..3) activeOutlets[i] = activeOutlets[i].copy(on = if (wantOn) 1 else 0)
          } else {
            val idx = outletNumber - 1
            activeOutlets[idx] = activeOutlets[idx].copy(on = if (wantOn) 1 else 0)
          }
          publishSnapshotLocked()
        }

        val cmd = MttlProtocolParser.formatOnoffCommand(outletNumber, wantOn)
        val ok = sendLinesToSocket(targetSocket, listOf(cmd))
        if (!ok) throw IllegalStateException("Failed to write command to strip socket")

        scope.launch {
          delay(550L)
          sendLinesToSocket(targetSocket, listOf("up:getinfo:all"))
        }
        Unit
      }
    }

  suspend fun requestRefreshNow(): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val sock =
          synchronized(lock) {
            activeSocket?.takeIf { !it.isClosed && it.isConnected }
              ?: throw IllegalStateException("Power strip not connected directly")
          }
        val ok = sendLinesToSocket(sock, listOf("up:power_report:1:vol", "up:getinfo:all"))
        if (!ok) throw IllegalStateException("Socket write failed")
      }
    }

  private fun sendLinesToSocket(target: Socket, lines: List<String>): Boolean {
    return try {
      val out =
        synchronized(lock) {
          if (activeSocket !== target || target.isClosed) return false
          activeOut ?: return false
        }
      val payload = lines.joinToString(separator = "\r\n", postfix = "\r\n").toByteArray(Charsets.UTF_8)
      synchronized(out) {
        out.write(payload)
        out.flush()
      }
      true
    } catch (_: Throwable) {
      synchronized(lock) {
        if (activeSocket === target) dropActiveLocked("write error")
      }
      false
    }
  }

  private fun dropActiveLocked(reason: String, resolveIp: Boolean = true) {
    activeReaderJob?.cancel()
    activeReaderJob = null
    activePollerJob?.cancel()
    activePollerJob = null
    runCatching { activeSocket?.close() }
    activeSocket = null
    activeOut = null
    activeVolt = 0f
    activeVoltAtMs = 0L
    connectedSinceMs = 0L
    lastTelemetryMs = 0L
    val ip = if (resolveIp) resolveLocalWifiIpv4() else _state.value.phoneIp
    _state.update { cur ->
      cur.copy(
        phoneIp = ip,
        isConnected = false,
        stripModel = "",
        stripMac = "",
        stripFw = "",
        connectedSinceMs = 0L,
        lastTelemetryMs = 0L,
        stripStatus = StripStatus(ip = ip, port = STRIP_PORT, on = false),
        lastError = if (reason == "replaced" || reason == "stopped") "" else cur.lastError,
        lastClientIp = lastClientIp,
        lastRxNote = if (reason == "replaced") lastRxNote else "$lastRxNote ($reason)",
      )
    }
  }

  private fun publishSnapshotLocked() {
    val now = System.currentTimeMillis()
    val ip = resolveLocalWifiIpv4()
    val ageSec = if (lastTelemetryMs > 0L) ((now - lastTelemetryMs) / 1000L).coerceAtLeast(0L) else -1L
    val validVolt = if (activeVolt > 0f && (now - activeVoltAtMs) < 60_000L) activeVolt else 0f
    val connected = activeSocket?.let { !it.isClosed && it.isConnected } == true
    val status =
      StripStatus(
        ip = ip,
        port = STRIP_PORT,
        on = connected,
        mac = activeMac,
        fw = activeFw,
        age = ageSec,
        v = validVolt,
        o = activeOutlets.toList(),
      )
    _state.value =
      DirectStripServerState(
        isListening = serverSocket?.isClosed == false,
        phoneIp = ip,
        port = STRIP_PORT,
        isConnected = connected,
        stripModel = activeModel,
        stripMac = activeMac,
        stripFw = activeFw,
        connectedSinceMs = connectedSinceMs,
        lastTelemetryMs = lastTelemetryMs,
        stripStatus = status,
        rawFrame = rawFrame,
        lastError = "",
        lastClientIp = lastClientIp,
        lastRxNote = lastRxNote,
      )
  }

  fun resolveLocalWifiIpv4(): String {
    return runCatching {
      val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
      val candidates = mutableListOf<Pair<Int, String>>()
      for (nif in interfaces) {
        if (!nif.isUp || nif.isLoopback || nif.isVirtual) continue
        val name = nif.name.lowercase(Locale.US)
        val priority =
          when {
            name.startsWith("wlan") || name.startsWith("wifi") || name.startsWith("ap") ||
              name.startsWith("swlan") || name.startsWith("softap") -> 0
            name.startsWith("eth") -> 1
            else -> 2
          }
        for (addr in nif.inetAddresses) {
          if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
            candidates += priority to addr.hostAddress.orEmpty()
          }
        }
      }
      candidates.minByOrNull { it.first }?.second.orEmpty()
    }.getOrDefault("")
  }
}
