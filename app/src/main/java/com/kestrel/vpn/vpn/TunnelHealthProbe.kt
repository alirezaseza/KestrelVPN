package com.kestrel.vpn.vpn
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.kestrel.vpn.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
enum class TunnelHealthOutcome {
    HEALTHY,
    TUNNEL_FAILED_INTERNET_OK,
    DEVICE_OFFLINE,
    /** The check itself crashed (not a verdict about the tunnel): never counted as healthy or as failed. */
    PROBE_ERROR
}
@Singleton
class TunnelHealthProbe @Inject constructor(
    @ApplicationContext private val context: Context,
    @Named("tunnel") private val tunnelClient: OkHttpClient,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) {
    suspend fun checkHealth(): TunnelHealthOutcome = withContext(ioDispatcher) {
        if (probeThroughTunnel()) {
            return@withContext TunnelHealthOutcome.HEALTHY
        }
        val physicalOnline = isUnderlyingPhysicalNetworkOnline()
        if (physicalOnline) {
            TunnelHealthOutcome.TUNNEL_FAILED_INTERNET_OK
        } else {
            TunnelHealthOutcome.DEVICE_OFFLINE
        }
    }
    /**
     * All endpoints are tried at the same time and the first success wins. The old sequential loop
     * waited for the full timeout of a blocked endpoint before even trying the next one, so a single
     * unreachable host (common behind filtering) delayed every health verdict - and with it failover -
     * by up to two timeouts. Losing probes are cancelled as soon as one endpoint answers.
     */
    private suspend fun probeThroughTunnel(): Boolean = coroutineScope {
        val results = Channel<Boolean>(Channel.UNLIMITED)
        val jobs = TUNNEL_ENDPOINTS.map { url ->
            launch { results.send(probeEndpoint(url)) }
        }
        var healthy = false
        repeat(TUNNEL_ENDPOINTS.size) {
            if (!healthy && results.receive()) healthy = true
        }
        jobs.forEach { it.cancel() }
        healthy
    }
    /** One 204 check. Cancelling the coroutine cancels the underlying OkHttp call. */
    private suspend fun probeEndpoint(url: String): Boolean {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "KestrelVPN/1.0")
            .header("Cache-Control", "no-cache")
            .get()
            .build()
        val call = tunnelClient.newCall(request)
        val done = CompletableDeferred<Boolean>()
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                done.complete(false)
            }
            override fun onResponse(call: Call, response: Response) {
                response.use { done.complete(it.code == 204) }
            }
        })
        return try {
            done.await()
        } finally {
            call.cancel()
        }
    }
    /**
     * Leak-safe: asks Android whether a physical network is validated instead of sending
     * our own HTTP requests over it (that would expose the real IP to the probe endpoints
     * while the user believes they are protected).
     * ANY validated physical network counts: with Wi-Fi that has no internet plus a working mobile
     * connection the old "first network found" check wrongly reported the device as offline.
     */
    private fun isUnderlyingPhysicalNetworkOnline(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        return physicalNetworks(cm).any { network ->
            cm.getNetworkCapabilities(network)
                ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        }
    }

    @Suppress("DEPRECATION")
    private fun physicalNetworks(cm: ConnectivityManager): List<Network> =
        cm.allNetworks.filter { network ->
            val caps = cm.getNetworkCapabilities(network) ?: return@filter false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN) &&
                (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
        }
    companion object {
        private val TUNNEL_ENDPOINTS = listOf(
            "https://www.gstatic.com/generate_204",
            "https://cp.cloudflare.com/generate_204",
            "https://www.google.com/generate_204"
        )
    }
}
