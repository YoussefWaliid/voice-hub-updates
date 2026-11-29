package com.example.data.remote

import com.example.data.model.ClapStatus
import com.example.data.model.DeviceInfo
import com.example.data.model.HeardConfig
import com.example.data.model.HeardEntry
import com.example.data.model.IrLearnStatus
import com.example.data.model.IrPinConfig
import com.example.data.model.IrSignal
import com.example.data.model.MicStatus
import com.example.data.model.RelayStatus
import com.example.data.model.SaveCommandRequest
import com.example.data.model.StripStatus
import com.example.data.model.VoiceCommand
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface VoiceHubApiService {

  // ---- Commands ----
  @GET("/api/commands")
  suspend fun getCommands(): List<VoiceCommand>

  @POST("/api/save")
  suspend fun saveCommand(@Body request: SaveCommandRequest): Response<ResponseBody>

  @FormUrlEncoded
  @POST("/api/run")
  suspend fun runCommand(@Field("id") id: Int): Response<ResponseBody>

  @FormUrlEncoded
  @POST("/api/delete")
  suspend fun deleteCommand(@Field("id") id: Int): Response<ResponseBody>

  @POST("/api/clear")
  suspend fun clearCommands(): Response<ResponseBody>

  // ---- Heard Log ----
  @GET("/api/heard")
  suspend fun getHeard(): List<HeardEntry>

  @POST("/api/heard/clear")
  suspend fun clearHeard(): Response<ResponseBody>

  @GET("/api/heard/cfg")
  suspend fun getHeardConfig(): HeardConfig

  @FormUrlEncoded
  @POST("/api/heard/cfg")
  suspend fun setHeardConfig(@Field("on") on: Int): Response<ResponseBody>

  // ---- Mic & Clap Control ----
  @GET("/api/mic")
  suspend fun getMicStatus(): MicStatus

  @FormUrlEncoded
  @POST("/api/mic")
  suspend fun saveMicConfig(
    @Field("g") gain: Int,
    @Field("v") threshold: Int,
  ): Response<ResponseBody>

  @GET("/api/clap")
  suspend fun getClapStatus(): ClapStatus

  @FormUrlEncoded
  @POST("/api/clap")
  suspend fun setClapEnabled(@Field("on") on: Int): Response<ResponseBody>

  @FormUrlEncoded
  @POST("/api/clap")
  suspend fun saveClapConfig(
    @Field("on") on: Int,
    @Field("p") minPeak: Int,
    @Field("x") maxPeak: Int,
    @Field("m2") doubleAction: Int,
    @Field("m3") tripleAction: Int,
  ): Response<ResponseBody>

  // ---- Relays ----
  @GET("/api/relay")
  suspend fun getRelayStatus(): RelayStatus

  @FormUrlEncoded
  @POST("/api/relay")
  suspend fun setRelay(
    @Field("n") relayNumber: Int,
    @Field("s") state: String,
  ): RelayStatus

  // ---- Power Strip (MTTL-W01) ----
  @GET("/api/strip/status")
  suspend fun getStripStatus(): StripStatus

  @FormUrlEncoded
  @POST("/api/strip/set")
  suspend fun setStripOutlet(
    @Field("n") outletNumber: Int,
    @Field("s") state: String,
  ): Response<ResponseBody>

  @POST("/api/strip/refresh")
  suspend fun refreshStrip(): Response<ResponseBody>

  @GET("/api/strip/raw")
  suspend fun getStripRaw(): Response<ResponseBody>

  // ---- IR Module ----
  @GET("/api/ir/cfg")
  suspend fun getIrConfig(): IrPinConfig

  @FormUrlEncoded
  @POST("/api/ir/cfg")
  suspend fun saveIrConfig(
    @Field("tx") tx: Int,
    @Field("rx") rx: Int,
  ): Response<ResponseBody>

  @POST("/api/ir/learn")
  suspend fun startIrLearn(): Response<ResponseBody>

  @GET("/api/ir/status")
  suspend fun getIrLearnStatus(): IrLearnStatus

  @GET("/api/ir/list")
  suspend fun getIrList(): List<IrSignal>

  @FormUrlEncoded
  @POST("/api/ir/save")
  suspend fun saveIrSignal(
    @Field("id") id: Int,
    @Field("name") name: String,
    @Field("khz") khz: Int,
    @Field("rep") rep: Int,
  ): Response<ResponseBody>

  @FormUrlEncoded
  @POST("/api/ir/send")
  suspend fun sendIrById(@Field("id") id: Int): Response<ResponseBody>

  @FormUrlEncoded
  @POST("/api/ir/send")
  suspend fun sendPendingIr(
    @Field("pending") pending: Int = 1,
    @Field("khz") khz: Int,
    @Field("rep") rep: Int,
  ): Response<ResponseBody>

  @FormUrlEncoded
  @POST("/api/ir/delete")
  suspend fun deleteIrSignal(@Field("id") id: Int): Response<ResponseBody>

  @GET("/api/ir/raw")
  suspend fun getIrRaw(@Query("id") id: Int): Response<ResponseBody>

  @POST("/api/ir/import")
  suspend fun importIrSignal(
    @Query("name") name: String,
    @Query("khz") khz: Int,
    @Query("rep") rep: Int,
    @Body pulsesPlainText: RequestBody,
  ): Response<ResponseBody>

  // ---- Device Info, Time, Serial Log, Say & Reboot ----
  @GET("/api/info")
  suspend fun getDeviceInfo(): DeviceInfo

  @FormUrlEncoded
  @POST("/api/time")
  suspend fun syncTime(@Field("ts") epochSeconds: Long): Response<ResponseBody>

  @GET("/api/log")
  suspend fun getSerialLog(@Query("since") since: Long): Response<ResponseBody>

  @POST("/api/log/clear")
  suspend fun clearSerialLog(): Response<ResponseBody>

  @FormUrlEncoded
  @POST("/api/say")
  suspend fun sendSay(@Field("text") text: String): Response<ResponseBody>

  @POST("/api/reboot")
  suspend fun rebootDevice(): Response<ResponseBody>

  @POST("/api/restore")
  suspend fun restoreDeviceBackup(): Response<ResponseBody>
}
