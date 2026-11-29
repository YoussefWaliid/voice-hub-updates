package com.example.data.remote

import com.example.data.model.MqttCommandDto
import com.example.data.model.MqttStripPayload
import com.example.data.model.StripOutlet
import com.example.data.model.StripStatus
import com.example.data.model.VoiceCommand
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.math.min
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class MqttConfig(
  val host: String,
  val port: Int,
  val username: String,
  val password: String,
  val prefix: String,
) {
  val isValid: Boolean
    get() = host.isNotBlank() && port in 1..65535 && prefix.isNotBlank()
}

data class MqttSnapshot(
  val isConnecting: Boolean = false,
  val brokerConnected: Boolean = false,
  val hubOnline: Boolean = false,
  val commands: List<VoiceCommand> = emptyList(),
  val stripStatus: StripStatus? = null,
  val relay1On: Boolean? = null,
  val relay2On: Boolean? = null,
  val lastError: String? = null,
)

class MqttClientManager {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val writeMutex = Mutex()
  private val packetIdGen = AtomicInteger(1)

  private val _snapshot = MutableStateFlow(MqttSnapshot())
  val snapshot: StateFlow<MqttSnapshot> = _snapshot.asStateFlow()

  private val _resultEvents =
    MutableSharedFlow<String>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
  val resultEvents: SharedFlow<String> = _resultEvents.asSharedFlow()

  @Volatile private var activeConfig: MqttConfig? = null
  @Volatile private var activeSocket: Socket? = null
  @Volatile private var activeOut: OutputStream? = null
  private var connectionJob: Job? = null

  fun connect(config: MqttConfig) {
    if (!config.isValid) {
      disconnect()
      _snapshot.value = MqttSnapshot(lastError = "Invalid MQTT configuration")
      return
    }
    if (activeConfig == config && connectionJob?.isActive == true) {
      return
    }
    disconnect()
    activeConfig = config
    _snapshot.value = MqttSnapshot(isConnecting = true)

    connectionJob =
      scope.launch {
        var backoffMs = 3_000L
        while (isActive && activeConfig == config) {
          _snapshot.update { it.copy(isConnecting = true, lastError = null) }
          val connectedOk = runSession(config)
          if (!isActive || activeConfig != config) break
          if (connectedOk) backoffMs = 3_000L
          delay(backoffMs)
          backoffMs = min(backoffMs * 2, 12_000L)
        }
      }
  }

  fun disconnect() {
    activeConfig = null
    connectionJob?.cancel()
    connectionJob = null
    closeSocketQuietly()
    _snapshot.value = MqttSnapshot()
  }

  private fun closeSocketQuietly() {
    val out = activeOut
    val sock = activeSocket
    activeOut = null
    activeSocket = null
    runCatching {
      out?.write(byteArrayOf(0xE0.toByte(), 0x00))
      out?.flush()
    }
    runCatching { sock?.close() }
  }

  private suspend fun runSession(config: MqttConfig): Boolean {
    var socket: Socket? = null
    var pingJob: Job? = null
    var wasConnected = false
    try {
      socket = openTlsSocket(config.host, config.port)
      val input = DataInputStream(socket.getInputStream())
      val output = socket.getOutputStream()

      val clientId = "voicehub-android-${System.currentTimeMillis().toString(36)}"
      output.write(encodeConnectPacket(clientId, config.username, config.password))
      output.flush()

      val connack = readPacket(input)
      if (connack.type != PACKET_CONNACK || connack.payload.size < 2) {
        throw IOException("Unexpected response to MQTT CONNECT")
      }
      val returnCode = connack.payload[1].toInt() and 0xFF
      if (returnCode != 0) {
        throw IOException(connackErrorMessage(returnCode))
      }

      activeSocket = socket
      activeOut = output
      wasConnected = true

      writePacket(encodeSubscribePacket(packetIdGen.getAndIncrement(), "${config.prefix}/#"))
      _snapshot.update {
        it.copy(
          isConnecting = false,
          brokerConnected = true,
          lastError = null,
        )
      }

      pingJob =
        scope.launch {
          while (isActive && activeSocket === socket) {
            delay(15_000L)
            try {
              writePacket(byteArrayOf(0xC0.toByte(), 0x00))
            } catch (_: Throwable) {
              runCatching { socket.close() }
              break
            }
          }
        }

      while (scope.isActive && activeConfig == config) {
        val pkt = readPacket(input)
        when (pkt.type) {
          PACKET_PUBLISH -> handleIncomingPublish(config.prefix, pkt, output)
          PACKET_PINGRESP, PACKET_SUBACK, PACKET_PUBACK -> Unit
        }
      }
    } catch (e: Throwable) {
      if (activeConfig == config) {
        _snapshot.update {
          it.copy(
            isConnecting = false,
            brokerConnected = false,
            lastError = e.localizedMessage ?: "MQTT disconnected",
          )
        }
      }
    } finally {
      pingJob?.cancel()
      if (activeSocket === socket) {
        activeSocket = null
        activeOut = null
      }
      runCatching { socket?.close() }
    }
    return wasConnected
  }

  private suspend fun handleIncomingPublish(prefix: String, pkt: MqttPacket, output: OutputStream) {
    val qos = (pkt.flags ushr 1) and 0x03
    val data = pkt.payload
    if (data.size < 2) return
    val topicLen = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
    var cursor = 2
    if (cursor + topicLen > data.size) return
    val topic = String(data, cursor, topicLen, StandardCharsets.UTF_8)
    cursor += topicLen

    if (qos > 0) {
      if (cursor + 2 > data.size) return
      val pidHi = data[cursor]
      val pidLo = data[cursor + 1]
      cursor += 2
      if (qos == 1) {
        runCatching { writePacket(byteArrayOf(0x40, 0x02, pidHi, pidLo), output) }
      }
    }

    val payloadStr =
      if (cursor < data.size) String(data, cursor, data.size - cursor, StandardCharsets.UTF_8)
      else ""

    val cleanPrefix = "$prefix/"
    if (!topic.startsWith(cleanPrefix)) return
    val subTopic = topic.removePrefix(cleanPrefix)

    when (subTopic) {
      "status" -> {
        val online = payloadStr.trim().equals("online", ignoreCase = true)
        _snapshot.update { it.copy(hubOnline = online) }
      }
      "commands" -> {
        val cmds = parseMqttCommands(payloadStr)
        _snapshot.update { it.copy(commands = cmds) }
      }
      "state/strip" -> {
        val strip = parseMqttStrip(payloadStr)
        if (strip != null) {
          _snapshot.update { it.copy(stripStatus = strip) }
        }
      }
      "state/relay/1" -> {
        val raw = payloadStr.trim()
        val isOn = raw == "1" || raw.equals("on", ignoreCase = true) || raw.equals("true", ignoreCase = true)
        _snapshot.update { it.copy(relay1On = isOn) }
      }
      "state/relay/2" -> {
        val raw = payloadStr.trim()
        val isOn = raw == "1" || raw.equals("on", ignoreCase = true) || raw.equals("true", ignoreCase = true)
        _snapshot.update { it.copy(relay2On = isOn) }
      }
      "result" -> {
        _resultEvents.tryEmit(payloadStr.trim())
      }
    }
  }

  suspend fun publishRun(commandId: Int): Result<Unit> =
    publish("cmd/run", commandId.toString())

  suspend fun publishStrip(outlet: Int, action: String): Result<Unit> =
    publish("cmd/strip", "$outlet:$action")

  suspend fun publishRelay(relayIndex: Int, action: String): Result<Unit> =
    publish("cmd/relay/$relayIndex", action)

  suspend fun publishIr(irId: Int): Result<Unit> =
    publish("cmd/ir", irId.toString())

  suspend fun publishSay(phrase: String): Result<Unit> =
    publish("cmd/say", phrase)

  suspend fun publish(subTopic: String, payload: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      val cfg = activeConfig ?: return@withContext Result.failure(IllegalStateException("MQTT not active"))
      if (!_snapshot.value.brokerConnected || activeOut == null) {
        return@withContext Result.failure(IOException("MQTT broker disconnected"))
      }
      runCatching {
        val fullTopic = "${cfg.prefix}/$subTopic"
        writePacket(encodePublishPacket(fullTopic, payload))
      }
    }

  private suspend fun writePacket(bytes: ByteArray, explicitOut: OutputStream? = null) {
    writeMutex.withLock {
      val out = explicitOut ?: activeOut ?: throw IOException("MQTT stream closed")
      out.write(bytes)
      out.flush()
    }
  }

  suspend fun testConnection(config: MqttConfig): Result<Boolean> =
    withContext(Dispatchers.IO) {
      if (!config.isValid) {
        return@withContext Result.failure(IllegalArgumentException("Invalid MQTT host, port, or prefix"))
      }
      var sock: Socket? = null
      try {
        sock = openTlsSocket(config.host, config.port, readTimeoutMs = 1_600)
        val input = DataInputStream(sock.getInputStream())
        val out = sock.getOutputStream()

        val clientId = "voicehub-test-${System.currentTimeMillis().toString(36)}"
        out.write(encodeConnectPacket(clientId, config.username, config.password))
        out.flush()

        val connack = readPacket(input)
        if (connack.type != PACKET_CONNACK || connack.payload.size < 2) {
          throw IOException("Invalid MQTT CONNACK")
        }
        val rc = connack.payload[1].toInt() and 0xFF
        if (rc != 0) throw IOException(connackErrorMessage(rc))

        out.write(encodeSubscribePacket(1, "${config.prefix}/status"))
        out.flush()

        var hubOnline = false
        val deadline = System.currentTimeMillis() + 1_400L
        while (System.currentTimeMillis() < deadline) {
          try {
            val pkt = readPacket(input)
            if (pkt.type == PACKET_PUBLISH) {
              val data = pkt.payload
              if (data.size >= 2) {
                val tLen = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
                var c = 2 + tLen
                val topic =
                  if (c <= data.size) String(data, 2, tLen, StandardCharsets.UTF_8) else ""
                val qos = (pkt.flags ushr 1) and 0x03
                if (qos > 0) c += 2
                val msg =
                  if (c < data.size) String(data, c, data.size - c, StandardCharsets.UTF_8).trim()
                  else ""
                if (topic == "${config.prefix}/status") {
                  hubOnline = msg.equals("online", ignoreCase = true)
                  break
                }
              }
            }
          } catch (_: IOException) {
            break
          }
        }
        runCatching {
          out.write(byteArrayOf(0xE0.toByte(), 0x00))
          out.flush()
        }
        Result.success(hubOnline)
      } catch (e: Throwable) {
        Result.failure(e)
      } finally {
        runCatching { sock?.close() }
      }
    }

  suspend fun executeOneShot(
    config: MqttConfig,
    publishSubTopic: String? = null,
    publishPayload: String? = null,
    publishExtras: List<Pair<String, String>> = emptyList(),
    publishResolver: ((MqttSnapshot) -> Pair<String, String>?)? = null,
    subscribeSubTopics: List<String> = emptyList(),
    waitAfterPublishMs: Long = 1_800L,
  ): Result<MqttSnapshot> =
    withContext(Dispatchers.IO) {
      if (!config.isValid) {
        return@withContext Result.failure(IllegalArgumentException("Invalid MQTT config"))
      }
      var sock: Socket? = null
      try {
        sock = openTlsSocket(config.host, config.port, readTimeoutMs = 3_000)
        val input = DataInputStream(sock.getInputStream())
        val out = sock.getOutputStream()

        val clientId = "voicehub-widget-${System.currentTimeMillis().toString(36)}"
        out.write(encodeConnectPacket(clientId, config.username, config.password))
        out.flush()

        val connack = readPacket(input)
        if (connack.type != PACKET_CONNACK || connack.payload.size < 2) {
          throw IOException("Invalid MQTT CONNACK")
        }
        val rc = connack.payload[1].toInt() and 0xFF
        if (rc != 0) throw IOException(connackErrorMessage(rc))

        val topicFilters =
          if (subscribeSubTopics.isEmpty()) listOf("${config.prefix}/#")
          else subscribeSubTopics.map { "${config.prefix}/$it" }
        out.write(encodeSubscribeTopicsPacket(1, topicFilters))
        out.flush()

        var snap = MqttSnapshot(brokerConnected = true)
        var gotStatus = false
        var gotSuback = false
        var sawOnlineTraffic = false

        fun parsePublish(pkt: MqttPacket): String? {
          val data = pkt.payload
          if (data.size < 2) return null
          val tLen = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
          var c = 2 + tLen
          val topic = if (c <= data.size) String(data, 2, tLen, StandardCharsets.UTF_8) else ""
          val qos = (pkt.flags ushr 1) and 0x03
          if (qos > 0) c += 2
          val msg = if (c < data.size) String(data, c, data.size - c, StandardCharsets.UTF_8) else ""
          val cleanPrefix = "${config.prefix}/"
          if (!topic.startsWith(cleanPrefix)) return null
          val sub = topic.removePrefix(cleanPrefix)
          when (sub) {
            "status" -> {
              gotStatus = true
              snap = snap.copy(hubOnline = msg.trim().equals("online", ignoreCase = true))
            }
            "commands" -> {
              val parsedCmds = parseMqttCommands(msg)
              if (parsedCmds.isNotEmpty()) sawOnlineTraffic = true
              snap = snap.copy(commands = parsedCmds)
            }
            "state/strip" -> {
              parseMqttStrip(msg)?.let {
                sawOnlineTraffic = true
                snap = snap.copy(stripStatus = it)
              }
            }
            "state/relay/1" -> {
              val raw = msg.trim()
              val isOn = raw == "1" || raw.equals("on", ignoreCase = true) || raw.equals("true", ignoreCase = true)
              sawOnlineTraffic = true
              snap = snap.copy(relay1On = isOn)
            }
            "state/relay/2" -> {
              val raw = msg.trim()
              val isOn = raw == "1" || raw.equals("on", ignoreCase = true) || raw.equals("true", ignoreCase = true)
              sawOnlineTraffic = true
              snap = snap.copy(relay2On = isOn)
            }
          }
          return sub
        }

        // Phase 1: Wait for SUBACK and initial retained burst (up to 1.6s)
        sock.soTimeout = 900
        val stripOnly = subscribeSubTopics.isNotEmpty()
        val retainedDeadline = System.currentTimeMillis() + 1_600L
        while (System.currentTimeMillis() < retainedDeadline) {
          try {
            val pkt = readPacket(input)
            when (pkt.type) {
              PACKET_SUBACK -> gotSuback = true
              PACKET_PUBLISH -> parsePublish(pkt)
            }
            val gotNeeded =
              if (stripOnly) {
                gotSuback && gotStatus && snap.stripStatus != null
              } else {
                gotSuback &&
                  gotStatus &&
                  snap.commands.isNotEmpty() &&
                  snap.stripStatus != null &&
                  snap.relay1On != null &&
                  snap.relay2On != null
              }
            if (gotNeeded) break
          } catch (_: IOException) {
            if (gotSuback) break else continue
          }
        }

        // Phase 2: Publish command(s) if requested and wait for result + fresh state updates
        val allPublishes = buildList {
          if (publishSubTopic != null && publishPayload != null) {
            add(publishSubTopic to publishPayload)
          }
          publishResolver?.invoke(snap)?.let { add(it) }
          addAll(publishExtras)
        }
        var gotResult = allPublishes.isEmpty()
        var commandFailed = false
        var stripUpdatedAfterPublish = false
        if (allPublishes.isNotEmpty()) {
          allPublishes.forEach { (subTopic, payload) ->
            out.write(encodePublishPacket("${config.prefix}/$subTopic", payload))
          }
          out.flush()

          sock.soTimeout = 900
          var postDeadline = System.currentTimeMillis() + waitAfterPublishMs
          while (System.currentTimeMillis() < postDeadline) {
            try {
              val pkt = readPacket(input)
              if (pkt.type == PACKET_PUBLISH) {
                val sub = parsePublish(pkt)
                if (sub == "state/strip") {
                  stripUpdatedAfterPublish = true
                  if (gotResult) break
                } else if (sub == "result") {
                  sawOnlineTraffic = true
                  gotResult = true
                  val data = pkt.payload
                  val tLen = if (data.size >= 2) (((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)) else 0
                  var c = 2 + tLen
                  val qos = (pkt.flags ushr 1) and 0x03
                  if (qos > 0) c += 2
                  val resText = if (c < data.size) String(data, c, data.size - c, StandardCharsets.UTF_8).trim() else ""
                  if (resText.endsWith(":fail", ignoreCase = true)) {
                    commandFailed = true
                    break
                  }
                  if (stripUpdatedAfterPublish) break
                  // Short grace window for updated state/strip if telemetry happens to follow right away
                  val graceEnd = System.currentTimeMillis() + 350L
                  if (graceEnd < postDeadline) postDeadline = graceEnd
                }
              }
            } catch (_: IOException) {
              if (gotResult) break
            }
          }
        }

        // If LWT "status" wasn't retained yet but the hub responded live or with retained payloads, mark online
        if (!gotStatus && sawOnlineTraffic) {
          snap = snap.copy(hubOnline = true)
        }
        if (commandFailed) {
          snap = snap.copy(lastError = "Command failed on ESP32")
        }

        runCatching {
          out.write(byteArrayOf(0xE0.toByte(), 0x00))
          out.flush()
        }
        Result.success(snap)
      } catch (e: Throwable) {
        Result.failure(e)
      } finally {
        runCatching { sock?.close() }
      }
    }

  private fun openTlsSocket(host: String, port: Int, readTimeoutMs: Int = 45_000): Socket {
    val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
    val socket = factory.createSocket()
    socket.connect(InetSocketAddress(host, port), 4_500)
    socket.soTimeout = readTimeoutMs
    (socket as? SSLSocket)?.startHandshake()
    return socket
  }

  private fun connackErrorMessage(code: Int): String =
    when (code) {
      1 -> "Unsupported MQTT protocol version"
      2 -> "Client ID rejected"
      3 -> "MQTT server unavailable"
      4 -> "Invalid MQTT username or password"
      5 -> "MQTT connection not authorized"
      else -> "MQTT rejected (code $code)"
    }

  private data class MqttPacket(val type: Int, val flags: Int, val payload: ByteArray)

  private fun readPacket(input: DataInputStream): MqttPacket {
    val first = input.read()
    if (first == -1) throw EOFException("MQTT stream closed")
    val type = (first ushr 4) and 0x0F
    val flags = first and 0x0F

    var multiplier = 1
    var remainingLen = 0
    var count = 0
    do {
      val digit = input.read()
      if (digit == -1) throw EOFException("MQTT stream closed while reading length")
      remainingLen += (digit and 0x7F) * multiplier
      multiplier *= 128
      count++
      if (count > 4) throw IOException("Malformed MQTT remaining length")
    } while ((digit and 0x80) != 0)

    val payload = ByteArray(remainingLen)
    if (remainingLen > 0) input.readFully(payload)
    return MqttPacket(type, flags, payload)
  }

  companion object {
    private const val PACKET_CONNACK = 2
    private const val PACKET_PUBLISH = 3
    private const val PACKET_PUBACK = 4
    private const val PACKET_SUBACK = 9
    private const val PACKET_PINGRESP = 13

    private val moshi: Moshi by lazy {
      Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    }
    private val commandsAdapter by lazy {
      moshi.adapter<List<MqttCommandDto>>(
        Types.newParameterizedType(List::class.java, MqttCommandDto::class.java),
      )
    }
    private val stripAdapter by lazy { moshi.adapter(MqttStripPayload::class.java) }

    fun parseMqttCommands(json: String): List<VoiceCommand> {
      if (json.isBlank()) return emptyList()
      return runCatching {
        commandsAdapter.fromJson(json).orEmpty().map { dto ->
          VoiceCommand(
            id = dto.id,
            name = dto.name,
            cat = dto.cat,
            phrases = emptyList(),
            steps = emptyList(),
          )
        }
      }.getOrDefault(emptyList())
    }

    fun parseMqttStrip(json: String): StripStatus? {
      if (json.isBlank()) return null
      return runCatching {
        val dto = stripAdapter.fromJson(json) ?: return null
        val outlets =
          List(4) { i ->
            StripOutlet(
              on = dto.o.getOrElse(i) { 0 },
              w = dto.w.getOrElse(i) { 0f },
              wh = 0L,
              t = dto.t.getOrElse(i) { 0 },
              ok = 1,
            )
          }
        StripStatus(
          on = dto.c != 0,
          v = dto.v,
          age = 0L,
          o = outlets,
        )
      }.getOrNull()
    }

    private fun encodeConnectPacket(clientId: String, username: String, password: String): ByteArray {
      val body = ByteArrayOutputStream()
      // Protocol name "MQTT" + Level 4
      writeUtf8(body, "MQTT")
      body.write(0x04)

      val hasUser = username.isNotEmpty()
      val hasPass = hasUser && password.isNotEmpty()
      var connectFlags = 0x02 // Clean session
      if (hasUser) connectFlags = connectFlags or 0x80
      if (hasPass) connectFlags = connectFlags or 0x40
      body.write(connectFlags)

      // Keep Alive = 30 seconds
      body.write(0x00)
      body.write(30)

      // Payload
      writeUtf8(body, clientId)
      if (hasUser) writeUtf8(body, username)
      if (hasPass) writeUtf8(body, password)

      return framePacket(0x10, body.toByteArray())
    }

    private fun encodeSubscribePacket(packetId: Int, topicFilter: String): ByteArray =
      encodeSubscribeTopicsPacket(packetId, listOf(topicFilter))

    private fun encodeSubscribeTopicsPacket(packetId: Int, topicFilters: List<String>): ByteArray {
      val body = ByteArrayOutputStream()
      body.write((packetId ushr 8) and 0xFF)
      body.write(packetId and 0xFF)
      topicFilters.forEach { filter ->
        writeUtf8(body, filter)
        body.write(0x00) // QoS 0
      }
      return framePacket(0x82, body.toByteArray())
    }

    private fun encodePublishPacket(topic: String, payload: String): ByteArray {
      val body = ByteArrayOutputStream()
      writeUtf8(body, topic)
      body.write(payload.toByteArray(StandardCharsets.UTF_8))
      return framePacket(0x30, body.toByteArray())
    }

    private fun writeUtf8(out: ByteArrayOutputStream, text: String) {
      val bytes = text.toByteArray(StandardCharsets.UTF_8)
      out.write((bytes.size ushr 8) and 0xFF)
      out.write(bytes.size and 0xFF)
      out.write(bytes)
    }

    private fun framePacket(headerByte: Int, body: ByteArray): ByteArray {
      val out = ByteArrayOutputStream(body.size + 5)
      out.write(headerByte)
      var len = body.size
      do {
        var encoded = len % 128
        len /= 128
        if (len > 0) encoded = encoded or 0x80
        out.write(encoded)
      } while (len > 0)
      out.write(body)
      return out.toByteArray()
    }
  }
}
