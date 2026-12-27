package com.vozreader.data.network

import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.util.concurrent.TimeUnit

object DohConfig {

    private const val CLOUDFLARE_DOH_URL = "https://cloudflare-dns.com/dns-query"
    private const val GOOGLE_DOH_URL = "https://dns.google/dns-query"

    fun createBootstrapClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    fun createCloudflareDns(bootstrapClient: OkHttpClient = createBootstrapClient()): Dns =
        DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url(CLOUDFLARE_DOH_URL.toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("1.1.1.1"),
                InetAddress.getByName("1.0.0.1"),
                InetAddress.getByName("2606:4700:4700::1111"),
                InetAddress.getByName("2606:4700:4700::1001"),
            )
            .build()

    fun createGoogleDns(bootstrapClient: OkHttpClient = createBootstrapClient()): Dns =
        DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url(GOOGLE_DOH_URL.toHttpUrl())
            .bootstrapDnsHosts(
                InetAddress.getByName("8.8.8.8"),
                InetAddress.getByName("8.8.4.4"),
                InetAddress.getByName("2001:4860:4860::8888"),
                InetAddress.getByName("2001:4860:4860::8844"),
            )
            .build()
}
