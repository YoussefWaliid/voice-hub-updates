package com.example.data.remote

import com.example.data.model.BackupIrSignal
import com.example.data.model.BackupPayload
import com.example.data.model.ClapStatus
import com.example.data.model.DeviceInfo
import com.example.data.model.HeardEntry
import com.example.data.model.IrLearnStatus
import com.example.data.model.IrPinConfig
import com.example.data.model.IrSignal
import com.example.data.model.MicStatus
import com.example.data.model.RelayStatus
import com.example.data.model.SaveCommandRequest
import com.example.data.model.StripStatus
import com.example.data.model.VoiceCommand
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

data class SerialLogChunk(
  val nextSince: Long,
  val text: String,
)

class HttpStatusException(val code: Int, override val message: String) : IOException(message)

class VoiceHubRepository(
  private val fastWidgetMode: Boolean = false,
) {

  private val currentBaseUrl = AtomicReference("")

  val moshi: Moshi =
    Moshi.Builder()
      .addLast(KotlinJsonAdapterFactory())
      .build()

  private val espDispatcher =
    Dispatcher().apply {
      maxRequests = 4
      maxRequestsPerHost = 1
    }

  private val okHttpClient: OkHttpClient =
    OkHttpClient.Builder()
      .dispatcher(espDispatcher)
      .connectionPool(ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
      .retryOnConnectionFailure(true)
      .addInterceptor(DynamicBaseUrlInterceptor { currentBaseUrl.get() })
      .connectTimeout(if (fastWidgetMode) 3500L else 4000L, TimeUnit.MILLISECONDS)
      .readTimeout(if (fastWidgetMode) 5500L else 8000L, TimeUnit.MILLISECONDS)
      .writeTimeout(if (fastWidgetMode) 5500L else 8000L, TimeUnit.MILLISECONDS)
      .build()

  private val api: VoiceHubApiService =
    Retrofit.Builder()
      .baseUrl("http://192.168.1.1/") // placeholder; rewritten dynamically per request
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(VoiceHubApiService::class.java)

  fun updateBaseUrl(url: String) {
    currentBaseUrl.set(url.trim())
  }

  fun currentBaseUrl(): String = currentBaseUrl.get()

  private suspend fun <T> safeCall(block: suspend () -> T): Result<T> =
    withContext(Dispatchers.IO) {
      runCatching { block() }
    }

  private fun Response<*>.ensureSuccess(): String {
    if (!isSuccessful) {
      throw HttpStatusException(code(), "HTTP ${code()}: ${message()}")
    }
    return ""
  }

  suspend fun getCommands(): Result<List<VoiceCommand>> = safeCall { api.getCommands() }

  suspend fun saveCommand(request: SaveCommandRequest): Result<Unit> = safeCall {
    api.saveCommand(request).ensureSuccess()
  }

  suspend fun runCommand(id: Int): Result<Unit> = safeCall {
    api.runCommand(id).ensureSuccess()
  }

  suspend fun deleteCommand(id: Int): Result<Unit> = safeCall {
    api.deleteCommand(id).ensureSuccess()
  }

  suspend fun clearCommands(): Result<Unit> = safeCall {
    api.clearCommands().ensureSuccess()
  }

  suspend fun getHeard(): Result<List<HeardEntry>> = safeCall { api.getHeard() }

  suspend fun clearHeard(): Result<Unit> = safeCall {
    api.clearHeard().ensureSuccess()
  }

  suspend fun getHeardEnabled(): Result<Boolean> = safeCall {
    api.getHeardConfig().isEnabled
  }

  suspend fun setHeardEnabled(enabled: Boolean): Result<Unit> = safeCall {
    api.setHeardConfig(if (enabled) 1 else 0).ensureSuccess()
  }

  suspend fun getMicStatus(): Result<MicStatus> = safeCall { api.getMicStatus() }

  suspend fun saveMicConfig(gain: Int, threshold: Int): Result<Unit> = safeCall {
    api.saveMicConfig(gain, threshold).ensureSuccess()
  }

  suspend fun getClapStatus(): Result<ClapStatus> = safeCall { api.getClapStatus() }

  suspend fun setClapEnabled(enabled: Boolean): Result<Unit> = safeCall {
    api.setClapEnabled(if (enabled) 1 else 0).ensureSuccess()
  }

  suspend fun saveClapConfig(
    enabled: Boolean,
    minPeak: Int,
    maxPeak: Int,
    doubleAction: Int,
    tripleAction: Int,
  ): Result<Unit> = safeCall {
    api.saveClapConfig(
      on = if (enabled) 1 else 0,
      minPeak = minPeak,
      maxPeak = maxPeak,
      doubleAction = doubleAction,
      tripleAction = tripleAction,
    ).ensureSuccess()
  }

  suspend fun getRelayStatus(): Result<RelayStatus> = safeCall { api.getRelayStatus() }

  suspend fun setRelay(relayNumber: Int, state: String): Result<RelayStatus> = safeCall {
    api.setRelay(relayNumber, state)
  }

  suspend fun getStripStatus(): Result<StripStatus> = safeCall { api.getStripStatus() }

  suspend fun setStripOutlet(outletNumber: Int, state: String): Result<Unit> = safeCall {
    val resp = api.setStripOutlet(outletNumber, state)
    if (resp.code() == 409) throw HttpStatusException(409, "Power strip not connected to hub")
    resp.ensureSuccess()
  }

  suspend fun refreshStrip(): Result<Unit> = safeCall {
    val resp = api.refreshStrip()
    if (resp.code() == 409) throw HttpStatusException(409, "Power strip not connected to hub")
    resp.ensureSuccess()
  }

  suspend fun getStripRaw(): Result<String> = safeCall {
    val resp = api.getStripRaw()
    resp.ensureSuccess()
    resp.body()?.string().orEmpty().trim()
  }

  suspend fun getIrConfig(): Result<IrPinConfig> = safeCall { api.getIrConfig() }

  suspend fun saveIrConfig(tx: Int, rx: Int): Result<Unit> = safeCall {
    api.saveIrConfig(tx, rx).ensureSuccess()
  }

  suspend fun startIrLearn(): Result<Unit> = safeCall {
    api.startIrLearn().ensureSuccess()
  }

  suspend fun getIrLearnStatus(): Result<IrLearnStatus> = safeCall { api.getIrLearnStatus() }

  suspend fun getIrList(): Result<List<IrSignal>> = safeCall { api.getIrList() }

  suspend fun saveIrSignal(id: Int, name: String, khz: Int, rep: Int): Result<Int> = safeCall {
    val resp = api.saveIrSignal(id, name, khz, rep)
    resp.ensureSuccess()
    resp.body()?.string()?.trim()?.toIntOrNull() ?: id
  }

  suspend fun sendIrById(id: Int): Result<Unit> = safeCall {
    api.sendIrById(id).ensureSuccess()
  }

  suspend fun sendPendingIr(khz: Int, rep: Int): Result<Unit> = safeCall {
    api.sendPendingIr(1, khz, rep).ensureSuccess()
  }

  suspend fun deleteIrSignal(id: Int): Result<Unit> = safeCall {
    api.deleteIrSignal(id).ensureSuccess()
  }

  suspend fun getDeviceInfo(): Result<DeviceInfo> = safeCall { api.getDeviceInfo() }

  suspend fun syncTime(epochSeconds: Long): Result<Unit> = safeCall {
    api.syncTime(epochSeconds).ensureSuccess()
  }

  suspend fun getSerialLog(since: Long): Result<SerialLogChunk> = safeCall {
    val resp = api.getSerialLog(since)
    resp.ensureSuccess()
    val next = resp.headers()["X-Next"]?.toLongOrNull() ?: since
    val text = resp.body()?.string().orEmpty()
    SerialLogChunk(nextSince = next, text = text)
  }

  suspend fun clearSerialLog(): Result<Unit> = safeCall {
    api.clearSerialLog().ensureSuccess()
  }

  suspend fun sendSay(text: String): Result<Unit> = safeCall {
    api.sendSay(text).ensureSuccess()
  }

  suspend fun rebootDevice(): Result<Unit> = safeCall {
    api.rebootDevice().ensureSuccess()
  }

  suspend fun restoreDeviceBackup(): Result<Unit> = safeCall {
    val resp = api.restoreDeviceBackup()
    when (resp.code()) {
      404 -> throw HttpStatusException(404, "NO_BACKUP")
      503 -> throw HttpStatusException(503, "BUSY")
      else -> resp.ensureSuccess()
    }
  }

  suspend fun exportBackupJson(): Result<String> = safeCall {
    val commands = api.getCommands()
    val irMeta = runCatching { api.getIrList() }.getOrDefault(emptyList())
    val irBackups = mutableListOf<BackupIrSignal>()
    for (sig in irMeta) {
      val rawResp = api.getIrRaw(sig.id)
      rawResp.ensureSuccess()
      val pulses =
        rawResp
          .body()
          ?.string()
          .orEmpty()
          .trim()
          .split(',')
          .mapNotNull { it.trim().toIntOrNull() }
      irBackups += BackupIrSignal(
        id = sig.id,
        name = sig.name,
        khz = sig.khz,
        rep = sig.rep,
        pulses = pulses,
      )
    }
    val isoFormatter =
      SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
      }
    val payload =
      BackupPayload(
        app = "voice-hub",
        version = 2,
        exported = isoFormatter.format(Date()),
        commands = commands,
        ir = irBackups,
      )
    moshi.adapter(BackupPayload::class.java).indent("  ").toJson(payload)
  }

  suspend fun parseBackupJson(json: String): Result<BackupPayload> = safeCall {
    val trimmed = json.trim()
    if (trimmed.startsWith("[")) {
      val listType = com.squareup.moshi.Types.newParameterizedType(List::class.java, VoiceCommand::class.java)
      val adapter = moshi.adapter<List<VoiceCommand>>(listType)
      val list = adapter.fromJson(trimmed).orEmpty()
      BackupPayload(commands = list)
    } else {
      val adapter = moshi.adapter(BackupPayload::class.java)
      adapter.fromJson(trimmed) ?: throw IOException("Invalid backup JSON")
    }
  }

  suspend fun importBackup(payload: BackupPayload, replaceExisting: Boolean): Result<Pair<Int, Int>> =
    safeCall {
      if (replaceExisting) {
        api.clearCommands().ensureSuccess()
        if (payload.ir.isNotEmpty()) {
          val existingIr = runCatching { api.getIrList() }.getOrDefault(emptyList())
          for (sig in existingIr) {
            api.deleteIrSignal(sig.id)
          }
        }
      }

      val idMap = mutableMapOf<String, String>()
      var irOk = 0
      val validIr = payload.ir.filter { it.name.isNotBlank() && it.pulses.size >= 5 }
      for (sig in validIr) {
        val body = sig.pulses.joinToString(",").toRequestBody("text/plain".toMediaType())
        val resp = api.importIrSignal(sig.name, sig.khz, sig.rep, body)
        if (resp.isSuccessful) {
          val newId = resp.body()?.string()?.trim().orEmpty()
          if (newId.isNotEmpty()) {
            idMap[sig.id.toString()] = newId
          }
          irOk++
        }
      }

      var cmdOk = 0
      val validCmds = payload.commands.filter { it.name.isNotBlank() && it.phrases.isNotEmpty() && it.steps.isNotEmpty() }
      for (cmd in validCmds) {
        val mappedSteps =
          cmd.steps.map { step ->
            if (step.type.equals("ir", ignoreCase = true) && validIr.isNotEmpty()) {
              step.copy(`val` = idMap[step.`val`] ?: step.`val`)
            } else {
              step
            }
          }
        val req =
          SaveCommandRequest(
            id = 0,
            name = cmd.name,
            cat = cmd.cat.ifBlank { "General" },
            phrases = cmd.phrases,
            steps = mappedSteps,
          )
        val resp = api.saveCommand(req)
        if (resp.isSuccessful) cmdOk++ else break
      }

      cmdOk to irOk
    }
}
