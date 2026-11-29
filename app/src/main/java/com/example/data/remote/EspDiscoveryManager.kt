package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.example.data.model.DeviceInfo
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class DiscoveredEspDevice(
  val ip: String,
  val wakeWord: String = "",
  val rssi: Int = 0,
  val uptimeSec: Long = 0L,
  val viaMdns: Boolean = false,
)

object EspDiscoveryManager {

  private val moshi: Moshi by lazy {
    Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  }
  private val infoAdapter by lazy { moshi.adapter(DeviceInfo::class.java) }

  private val probeClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(900L, TimeUnit.MILLISECONDS)
      .readTimeout(1_100L, TimeUnit.MILLISECONDS)
      .writeTimeout(900L, TimeUnit.MILLISECONDS)
      .build()
  }

  /**
   * Probes whether the given host (e.g. "http://192.168.1.15" or "192.168.1.15") responds to
   * Voice Hub's `/api/info` endpoint right now on the active network.
   */
  suspend fun probeHost(hostOrUrl: String): DiscoveredEspDevice? = withContext(Dispatchers.IO) {
    val cleanIp = extractHost(hostOrUrl) ?: return@withContext null
    probeInfoEndpoint(cleanIp, viaMdns = false)
  }

  fun isWifiActive(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val active = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(active) ?: return false
    return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
  }

  fun getLocalWifiIpv4(context: Context): String? {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return null
    val active = cm.activeNetwork ?: return null
    val caps = cm.getNetworkCapabilities(active) ?: return null
    if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null
    val links = cm.getLinkProperties(active) ?: return null
    return links.linkAddresses
      .asSequence()
      .map { it.address }
      .filterIsInstance<Inet4Address>()
      .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
      ?.hostAddress
  }

  /**
   * Runs mDNS (`_http._tcp.`) and parallel `/24` LAN probing simultaneously so Voice Hub
   * ESP32 devices are found reliably even when mDNS multicast is blocked by the router.
   */
  suspend fun discoverOnLan(
    context: Context,
    preferredHost: String = "",
  ): List<DiscoveredEspDevice> = withContext(Dispatchers.IO) {
    val results = linkedMapOf<String, DiscoveredEspDevice>()

    coroutineScope {
      val mdnsDeferred = async { discoverViaMdns(context) }
      val subnetDeferred = async { scanLocalSubnet(context, preferredHost) }

      val mdnsHits = runCatching { mdnsDeferred.await() }.getOrDefault(emptyList())
      val subnetHits = runCatching { subnetDeferred.await() }.getOrDefault(emptyList())

      (mdnsHits + subnetHits).forEach { dev ->
        val existing = results[dev.ip]
        if (existing == null || (dev.viaMdns && !existing.viaMdns)) {
          results[dev.ip] = dev
        }
      }
    }

    results.values.sortedWith(compareByDescending<DiscoveredEspDevice> { it.wakeWord.isNotBlank() }.thenBy { it.ip })
  }

  private suspend fun discoverViaMdns(context: Context): List<DiscoveredEspDevice> =
    withContext(Dispatchers.IO) {
      val nsd = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return@withContext emptyList()
      val discoveredIps = linkedSetOf<String>()

      val listener =
        object : NsdManager.DiscoveryListener {
          override fun onDiscoveryStarted(regType: String) {}

          override fun onServiceFound(service: NsdServiceInfo) {
            if (!service.serviceType.contains("_http._tcp")) return
            val nameLower = service.serviceName.lowercase()
            if (nameLower.contains("voice") || nameLower.contains("esp") || nameLower.contains("hub")) {
              resolveNsdService(nsd, service) { ip ->
                if (!ip.isNullOrBlank()) {
                  synchronized(discoveredIps) { discoveredIps += ip }
                }
              }
            }
          }

          override fun onServiceLost(service: NsdServiceInfo) {}
          override fun onDiscoveryStopped(serviceType: String) {}
          override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
          override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }

      runCatching {
        nsd.discoverServices("_http._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
        delay(2_100L)
        runCatching { nsd.stopServiceDiscovery(listener) }
      }

      val ipsSnapshot = synchronized(discoveredIps) { discoveredIps.toList() }
      coroutineScope {
        ipsSnapshot.map { ip -> async { probeInfoEndpoint(ip, viaMdns = true) } }
          .awaitAll()
          .filterNotNull()
      }
    }

  @Suppress("DEPRECATION")
  private fun resolveNsdService(
    nsd: NsdManager,
    service: NsdServiceInfo,
    onIp: (String?) -> Unit,
  ) {
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        nsd.registerServiceInfoCallback(
          service,
          Runnable::run,
          object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
            override fun onServiceUpdated(info: NsdServiceInfo) {
              val ipv4 = info.hostAddresses.firstOrNull { it is Inet4Address }?.hostAddress
              onIp(ipv4)
              runCatching { nsd.unregisterServiceInfoCallback(this) }
            }
            override fun onServiceLost() {}
            override fun onServiceInfoCallbackUnregistered() {}
          },
        )
      } else {
        nsd.resolveService(
          service,
          object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
              onIp(serviceInfo.host?.hostAddress)
            }
          },
        )
      }
    }
  }

  private suspend fun scanLocalSubnet(
    context: Context,
    preferredHost: String,
  ): List<DiscoveredEspDevice> = coroutineScope {
    val localIp = getLocalWifiIpv4(context) ?: return@coroutineScope emptyList()
    val prefix = extractSubnetPrefix(localIp) ?: return@coroutineScope emptyList()
    val ownLastOctet = localIp.substringAfterLast('.').toIntOrNull()
    val preferredIp = extractHost(preferredHost)

    val candidates = buildList {
      if (!preferredIp.isNullOrBlank() && preferredIp.startsWith("$prefix.")) {
        add(preferredIp)
      }
      for (host in 2..254) {
        if (host == ownLastOctet) continue
        val candidate = "$prefix.$host"
        if (candidate != preferredIp) add(candidate)
      }
    }

    val gate = Semaphore(36)
    candidates
      .map { ip ->
        async(Dispatchers.IO) {
          gate.withPermit {
            if (!isTcpPortOpen(ip, 80, timeoutMs = 260)) return@withPermit null
            probeInfoEndpoint(ip, viaMdns = false)
          }
        }
      }
      .awaitAll()
      .filterNotNull()
  }

  private fun isTcpPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean =
    runCatching {
      Socket().use { socket ->
        socket.connect(InetSocketAddress(ip, port), timeoutMs)
        true
      }
    }.getOrDefault(false)

  private fun probeInfoEndpoint(ip: String, viaMdns: Boolean): DiscoveredEspDevice? {
    val req = Request.Builder().url("http://$ip/api/info").get().build()
    return runCatching {
      probeClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        val body = resp.body?.string().orEmpty()
        parseDiscoveredDevice(ip = ip, body = body, viaMdns = viaMdns)
      }
    }.getOrNull()
  }

  internal fun extractHost(input: String): String? {
    val clean =
      input
        .trim()
        .removePrefix("http://")
        .removePrefix("https://")
        .substringBefore('/')
        .substringBefore(':')
        .trim()
    return clean.takeIf { it.isNotEmpty() }
  }

  internal fun extractSubnetPrefix(localIpv4: String): String? {
    val parts = localIpv4.trim().split('.')
    if (parts.size != 4) return null
    val valid = parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }
    return if (valid) "${parts[0]}.${parts[1]}.${parts[2]}" else null
  }

  internal fun parseDiscoveredDevice(
    ip: String,
    body: String,
    viaMdns: Boolean,
  ): DiscoveredEspDevice? {
    if (body.isBlank() || !body.trimStart().startsWith("{")) return null
    val info = runCatching { infoAdapter.fromJson(body) }.getOrNull() ?: return null
    val looksLikeVoiceHub =
      info.ip.isNotBlank() || info.wake.isNotBlank() || info.heap > 0L || info.vs.isNotBlank()
    if (!looksLikeVoiceHub) return null
    return DiscoveredEspDevice(
      ip = info.ip.ifBlank { ip },
      wakeWord = info.wake,
      rssi = info.rssi,
      uptimeSec = info.up,
      viaMdns = viaMdns,
    )
  }
}
