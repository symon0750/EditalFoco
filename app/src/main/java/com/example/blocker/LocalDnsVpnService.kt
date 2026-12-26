package com.example.blocker

import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.EditalFocoApp
import com.example.R
import com.example.domain.BlockTargetType
import com.example.domain.DomainNormalizer
import com.example.timer.FocusNotificationChannels
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.nio.ByteBuffer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Resolves upstream IPv4 DNS servers from the device's non-VPN network LinkProperties.
 * Falls back to 1.1.1.1 only when no usable system IPv4 DNS server is present.
 */
object DnsUpstreamResolver {
    const val FALLBACK_DNS_IP = "1.1.1.1"
    const val VPN_DNS_IP = "10.111.222.1"

    fun filterUsableIpv4Servers(candidates: List<InetAddress>): List<InetAddress> {
        return candidates
            .filterIsInstance<Inet4Address>()
            .filter { addr ->
                val host = addr.hostAddress.orEmpty()
                !addr.isLoopbackAddress &&
                    !addr.isAnyLocalAddress &&
                    !addr.isMulticastAddress &&
                    !addr.isLinkLocalAddress &&
                    host != VPN_DNS_IP &&
                    host.isNotBlank()
            }
            .distinctBy { it.hostAddress }
    }

    fun selectUpstreams(candidates: List<InetAddress>): List<InetAddress> {
        val usable = filterUsableIpv4Servers(candidates)
        return if (usable.isNotEmpty()) usable else listOf(InetAddress.getByName(FALLBACK_DNS_IP))
    }

    fun readSystemDnsServers(connectivityManager: ConnectivityManager?): List<InetAddress> {
        if (connectivityManager == null) return emptyList()
        return runCatching {
            val collected = mutableListOf<InetAddress>()
            // Prefer active non-VPN network first, then scan other connected non-VPN networks
            val active = connectivityManager.activeNetwork
            if (active != null) {
                val caps = connectivityManager.getNetworkCapabilities(active)
                if (caps != null && !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    connectivityManager.getLinkProperties(active)?.dnsServers?.let { collected += it }
                }
            }
            if (collected.isEmpty()) {
                @Suppress("DEPRECATION")
                connectivityManager.allNetworks.forEach { net ->
                    val caps = connectivityManager.getNetworkCapabilities(net) ?: return@forEach
                    if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                        connectivityManager.getLinkProperties(net)?.dnsServers?.let { collected += it }
                    }
                }
            }
            filterUsableIpv4Servers(collected)
        }.getOrDefault(emptyList())
    }
}

/**
 * Layer 4: Local DNS-only VpnService.
 * Intercepts UDP port 53 packets sent to 10.111.222.1, returns NXDOMAIN locally for domains
 * matching user rules (via boundary-safe RN010 matching), and forwards allowed queries to
 * the system's upstream DNS resolver(s) using protect(socket).
 */
class LocalDnsVpnService : VpnService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var vpnInterface: ParcelFileDescriptor? = null
    private var cachedUpstreams: List<InetAddress> = emptyList()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            stopSelf()
            return START_NOT_STICKY
        }
        startVpn()
        return START_STICKY
    }

    private fun startVpn() {
        if (vpnInterface != null) return
        FocusNotificationChannels.ensureCreated(this)
        val notification = NotificationCompat.Builder(this, FocusNotificationChannels.BLOCKER)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(getString(R.string.notif_blocker_active_title))
            .setContentText("Filtragem local de sites ativa")
            .setOngoing(true)
            .setContentIntent(FocusNotificationChannels.mainActivityIntent(this, "focus"))
            .build()
        startForeground(FocusNotificationChannels.NOTIF_ID_BLOCKER_SERVICE, notification)

        // Capture system DNS BEFORE establishing our VPN tunnel
        val cm = getSystemService(ConnectivityManager::class.java)
        val detected = DnsUpstreamResolver.readSystemDnsServers(cm)
        cachedUpstreams = DnsUpstreamResolver.selectUpstreams(detected)
        activeUpstreamServers = cachedUpstreams.mapNotNull { it.hostAddress }

        val builder = Builder()
            .setSession("EditalFoco DNS")
            .setMtu(1500)
            .addAddress(VPN_CLIENT_IP, 32)
            .addDnsServer(DnsUpstreamResolver.VPN_DNS_IP)
            .addRoute(DnsUpstreamResolver.VPN_DNS_IP, 32)

        vpnInterface = runCatching { builder.establish() }.getOrNull() ?: run {
            stopSelf()
            return
        }
        isRunning = true

        val pfd = vpnInterface ?: return
        scope.launch {
            val input = FileInputStream(pfd.fileDescriptor)
            val output = FileOutputStream(pfd.fileDescriptor)
            val buffer = ByteArray(4096)
            val app = applicationContext as? EditalFocoApp

            while (isActive) {
                val length = runCatching { input.read(buffer) }.getOrDefault(-1)
                if (length <= 0) continue

                val packet = buffer.copyOf(length)
                val parsed = DnsPacketCodec.parseIpv4UdpDns(packet) ?: continue
                if (parsed.dstPort != 53) continue

                val domain = DnsPacketCodec.extractQueryDomain(parsed.dnsPayload)
                val blockedDomains = app?.container?.repository?.getEnabledBlockRulesSync()
                    ?.filter { it.targetType == BlockTargetType.WEBSITE_DOMAIN }
                    ?.map { it.identifier }
                    .orEmpty()

                val isBlocked = domain != null && blockedDomains.any { rule ->
                    DomainNormalizer.matchesDomainRule(domain, rule)
                }

                val responseDns = if (isBlocked) {
                    lastBlockedDomain = domain
                    DnsPacketCodec.buildNxDomainResponse(parsed.dnsPayload)
                } else {
                    forwardDnsQuery(parsed.dnsPayload)
                } ?: continue

                val ipReply = DnsPacketCodec.buildIpv4UdpReply(
                    request = parsed,
                    payload = responseDns,
                )
                runCatching {
                    synchronized(output) {
                        output.write(ipReply)
                    }
                }
            }
        }
    }

    private fun forwardDnsQuery(query: ByteArray): ByteArray? {
        val cm = getSystemService(ConnectivityManager::class.java)
        val liveServers = DnsUpstreamResolver.readSystemDnsServers(cm)
        val upstreams = if (liveServers.isNotEmpty()) {
            cachedUpstreams = liveServers
            activeUpstreamServers = liveServers.mapNotNull { it.hostAddress }
            liveServers
        } else {
            cachedUpstreams.ifEmpty { DnsUpstreamResolver.selectUpstreams(emptyList()) }
        }

        for (upstream in upstreams) {
            val response = runCatching {
                DatagramSocket().use { socket ->
                    protect(socket)
                    socket.soTimeout = 2_000
                    socket.send(DatagramPacket(query, query.size, upstream, 53))
                    val respBuf = ByteArray(2048)
                    val respPacket = DatagramPacket(respBuf, respBuf.size)
                    socket.receive(respPacket)
                    respBuf.copyOf(respPacket.length)
                }
            }.getOrNull()
            if (response != null) return response
        }
        return null
    }

    private fun stopVpn() {
        isRunning = false
        activeUpstreamServers = emptyList()
        runCatching { vpnInterface?.close() }
        vpnInterface = null
    }

    override fun onDestroy() {
        stopVpn()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.blocker.STOP_VPN"
        private const val VPN_CLIENT_IP = "10.111.222.2"

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var lastBlockedDomain: String? = null
            private set

        @Volatile
        var activeUpstreamServers: List<String> = emptyList()
            private set
    }
}

data class ParsedUdpPacket(
    val srcIp: ByteArray,
    val dstIp: ByteArray,
    val srcPort: Int,
    val dstPort: Int,
    val dnsPayload: ByteArray,
)

object DnsPacketCodec {
    fun parseIpv4UdpDns(packet: ByteArray): ParsedUdpPacket? {
        if (packet.size < 28) return null
        val version = (packet[0].toInt() ushr 4) and 0x0F
        if (version != 4) return null
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || packet.size < ihl + 8) return null
        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return null // UDP only

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)
        val srcPort = ((packet[ihl].toInt() and 0xFF) shl 8) or (packet[ihl + 1].toInt() and 0xFF)
        val dstPort = ((packet[ihl + 2].toInt() and 0xFF) shl 8) or (packet[ihl + 3].toInt() and 0xFF)
        val udpLen = ((packet[ihl + 4].toInt() and 0xFF) shl 8) or (packet[ihl + 5].toInt() and 0xFF)
        val payloadEnd = minOf(packet.size, ihl + udpLen)
        if (payloadEnd <= ihl + 8) return null
        val payload = packet.copyOfRange(ihl + 8, payloadEnd)
        return ParsedUdpPacket(srcIp, dstIp, srcPort, dstPort, payload)
    }

    fun extractQueryDomain(dns: ByteArray): String? {
        if (dns.size < 13) return null
        var pos = 12
        val labels = mutableListOf<String>()
        while (pos < dns.size) {
            val len = dns[pos].toInt() and 0xFF
            if (len == 0) break
            if ((len and 0xC0) != 0) return null // compressed pointer not expected in first question
            pos++
            if (pos + len > dns.size) return null
            labels += String(dns, pos, len, Charsets.US_ASCII)
            pos += len
        }
        return if (labels.isEmpty()) null else labels.joinToString(".")
    }

    fun buildNxDomainResponse(query: ByteArray): ByteArray? {
        if (query.size < 12) return null
        val resp = query.copyOf()
        // QR = 1, preserve RD, set RA = 1, RCODE = 3 (NXDOMAIN)
        resp[2] = ((resp[2].toInt() and 0x01) or 0x80).toByte()
        resp[3] = 0x83.toByte()
        // Zero ANCOUNT, NSCOUNT, ARCOUNT
        resp[6] = 0; resp[7] = 0
        resp[8] = 0; resp[9] = 0
        resp[10] = 0; resp[11] = 0
        return resp
    }

    fun buildIpv4UdpReply(request: ParsedUdpPacket, payload: ByteArray): ByteArray {
        val udpLength = 8 + payload.size
        val totalLength = 20 + udpLength
        val buf = ByteBuffer.allocate(totalLength)

        // IPv4 header
        buf.put(0x45.toByte()) // v4, IHL 5
        buf.put(0x00.toByte())
        buf.putShort(totalLength.toShort())
        buf.putShort(0) // id
        buf.putShort(0) // flags/frag
        buf.put(64.toByte()) // TTL
        buf.put(17.toByte()) // UDP
        buf.putShort(0) // checksum placeholder
        buf.put(request.dstIp) // swap src/dst
        buf.put(request.srcIp)

        // UDP header
        buf.putShort(request.dstPort.toShort())
        buf.putShort(request.srcPort.toShort())
        buf.putShort(udpLength.toShort())
        buf.putShort(0) // optional checksum for IPv4 UDP
        buf.put(payload)

        val bytes = buf.array()
        val checksum = ipHeaderChecksum(bytes, 20)
        bytes[10] = ((checksum ushr 8) and 0xFF).toByte()
        bytes[11] = (checksum and 0xFF).toByte()
        return bytes
    }

    private fun ipHeaderChecksum(header: ByteArray, length: Int): Int {
        var sum = 0
        var i = 0
        while (i < length) {
            if (i == 10) {
                i += 2
                continue
            }
            val word = ((header[i].toInt() and 0xFF) shl 8) or (header[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        return sum.inv() and 0xFFFF
    }
}
