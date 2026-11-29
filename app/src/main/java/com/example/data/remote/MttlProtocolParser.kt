package com.example.data.remote

import com.example.data.model.StripOutlet
import java.util.Locale

data class MttlBootInfo(
  val model: String,
  val mac: String,
  val fw: String,
)

data class MttlTelemetryFrame(
  val outlets: List<StripOutlet>,
  val rawBody: String,
)

object MttlProtocolParser {

  private fun String.isExactHex(len: Int): Boolean {
    if (length != len) return false
    return all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
  }

  // up:bootinfo:<MODEL>;<MAC1>;<MAC2>;<FW>;connect
  fun parseBootInfo(line: String): MttlBootInfo? {
    val trimmed = line.trim()
    if (!trimmed.startsWith("up:bootinfo:")) return null
    val parts = trimmed.removePrefix("up:bootinfo:").split(';')
    if (parts.size != 5) return null
    val model = parts[0].trim()
    val mac1 = parts[1].trim()
    val mac2 = parts[2].trim()
    val fw = parts[3].trim()
    val action = parts[4].trim()
    if (model.isEmpty() || model.length > 32) return null
    if (!mac1.isExactHex(12) || !mac2.isExactHex(12) || !mac1.equals(mac2, ignoreCase = true)) {
      return null
    }
    if (fw.isEmpty() || fw.length > 64 || action != "connect") return null
    return MttlBootInfo(
      model = model,
      mac = mac1.uppercase(Locale.US),
      fw = fw,
    )
  }

  // Tolerant fallback for MTTL firmware variants or reconnect handshakes
  fun parseFlexibleBootInfo(line: String): MttlBootInfo? {
    val trimmed = line.trim()
    if (!trimmed.startsWith("up:bootinfo:", ignoreCase = true)) return null
    val parts = trimmed.substring(12).split(';')
    if (parts.size < 4) return null
    val model = parts[0].trim().ifEmpty { "MTTL-W01" }.take(32)
    val mac = parts.drop(1).firstOrNull { it.trim().isExactHex(12) }?.trim()?.uppercase(Locale.US).orEmpty()
    val fw = parts.getOrNull(3)?.trim().orEmpty().take(64)
    return MttlBootInfo(model = model, mac = mac, fw = fw)
  }

  // up:getinfo:1:<rec>:2:<rec>:3:<rec>:4:<rec> (body excludes "up:getinfo:")
  fun parseGetInfoBody(body: String): MttlTelemetryFrame? {
    val parts = body.split(':')
    if (parts.size != 8) return null
    val out = MutableList<StripOutlet?>(4) { null }
    for (k in 0..3) {
      val ch = parts[k * 2].toIntOrNull() ?: return null
      if (ch !in 1..4 || out[ch - 1] != null) return null
      val fields = parts[k * 2 + 1].split(';')
      if (fields.size != 12) return null
      if (!fields[6].isExactHex(8) || !fields[10].isExactHex(2)) return null
      val isOn = fields[1] == "on"
      val ovOk = fields[3] == "on"
      val htOk = fields[4] == "on"
      val mw = fields[5].toLongOrNull() ?: 0L
      val watts = mw / 1000.0f
      val wh = fields[6].toLongOrNull(16) ?: 0L
      val ev = fields[10].toIntOrNull(16) ?: 0
      val temp = fields[11].toIntOrNull() ?: 0
      out[ch - 1] =
        StripOutlet(
          on = if (isOn) 1 else 0,
          w = watts,
          wh = wh,
          t = temp,
          ok = if (ovOk && htOk && ev == 0) 1 else 0,
        )
    }
    val finalOutlets = out.map { it ?: return null }
    return MttlTelemetryFrame(
      outlets = finalOutlets,
      rawBody = body.take(900),
    )
  }

  // up:power_report:1:vol:<millivolt_or_volt> (also supports up:event:power_report:...)
  fun parseVoltLine(rawLine: String): Float? {
    val line = normalizeEventPrefix(rawLine.trim())
    if (!line.startsWith("up:power_report:")) return null
    var e = line.length - 1
    while (e >= 0 && !line[e].isDigit()) e--
    if (e < 0) return null
    var b = e
    while (b > 0 && line[b - 1].isDigit()) b--
    val rawVal = line.substring(b, e + 1).toLongOrNull() ?: return null
    val volts = if (rawVal >= 1000L) rawVal / 1000.0f else rawVal.toFloat()
    return if (volts in 80f..400f) volts else null
  }

  // up:onoff:<1-4>:<on|off> (also supports up:event:onoff:...)
  fun parseOnoffEcho(rawLine: String): Pair<Int, Boolean>? {
    val line = normalizeEventPrefix(rawLine.trim())
    if (!line.startsWith("up:onoff:") || line.length < 13) return null
    val ch = line.substring(9, 10).toIntOrNull() ?: return null
    if (ch !in 1..4 || line[10] != ':') return null
    return when (line.substring(11).lowercase(Locale.US)) {
      "on" -> ch to true
      "off" -> ch to false
      else -> null
    }
  }

  fun normalizeEventPrefix(line: String): String =
    if (line.startsWith("up:event:")) "up:${line.removePrefix("up:event:")}" else line

  fun formatOnoffCommand(outletNumber: Int, turnOn: Boolean): String =
    "up:onoff:${outletNumber.coerceIn(0, 4)}:${if (turnOn) "on" else "off"}"

  fun formatRawDiagnostic(raw: String): String {
    if (raw.isBlank()) return "No telemetry frame received yet"
    val parts = raw.split(':')
    return if (parts.size == 8) {
      (0..3).joinToString("\n") { k ->
        val fields = parts[k * 2 + 1].split(';').mapIndexed { idx, v -> "F$idx=$v" }.joinToString(" ")
        "outlet ${parts[k * 2]} -> $fields"
      }
    } else {
      raw
    }
  }
}
