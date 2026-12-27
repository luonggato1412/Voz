package com.vozreader.data.network

import com.vozreader.data.local.DohProvider
import com.vozreader.data.local.NetworkPreferencesRepository
import okhttp3.Dns
import java.net.InetAddress
import java.net.UnknownHostException

/**
 * Dynamic OkHttp [Dns] wrapper that switches live between Cloudflare DoH, Google DoH,
 * and System DNS based on DataStore preferences without requiring an app restart.
 */
class DynamicDns(
    private val preferencesRepository: NetworkPreferencesRepository,
    private val cloudflareDns: Dns = DohConfig.createCloudflareDns(),
    private val googleDns: Dns = DohConfig.createGoogleDns(),
    private val systemDns: Dns = Dns.SYSTEM,
) : Dns {

    override fun lookup(hostname: String): List<InetAddress> {
        val provider = preferencesRepository.dohSettings.value.effectiveProvider
        val primaryDns = when (provider) {
            DohProvider.CLOUDFLARE -> cloudflareDns
            DohProvider.GOOGLE -> googleDns
            DohProvider.SYSTEM -> return systemDns.lookup(hostname)
        }

        return try {
            primaryDns.lookup(hostname)
        } catch (e: UnknownHostException) {
            // Fall back to system DNS if DoH endpoint is unreachable (e.g., captive portal / offline LAN).
            try {
                systemDns.lookup(hostname)
            } catch (_: UnknownHostException) {
                throw e
            }
        }
    }
}
