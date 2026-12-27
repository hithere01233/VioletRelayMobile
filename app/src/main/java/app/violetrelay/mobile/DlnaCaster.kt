package app.violetrelay.mobile

import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.OpenableColumns
import java.io.RandomAccessFile
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

data class DlnaReceiver(val name: String, val host: String, val controlUrl: String)

class DlnaCaster(private val context: Context) {
    @Volatile private var server: ServerSocket? = null
    @Volatile private var serving = false
    @Volatile private var selectedUri: Uri? = null
    @Volatile private var mediaLength: Long = -1
    @Volatile private var mediaMime: String = "video/mp4"
    @Volatile private var mediaName: String = "video"
    @Volatile private var mediaUrl: String? = null
    private val devices = CopyOnWriteArrayList<DlnaReceiver>()
    private var multicastLock: WifiManager.MulticastLock? = null

    fun discover(onUpdate: (List<DlnaReceiver>) -> Unit) {
        devices.clear()
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        multicastLock = wifi.createMulticastLock("VioletRelayDLNA").apply {
            setReferenceCounted(false)
            acquire()
        }
        thread(name = "violet-ssdp", isDaemon = true) {
            try {
                DatagramSocket().use { socket ->
                    socket.soTimeout = 1200
                    val target = InetAddress.getByName("239.255.255.250")
                    val request = ("M-SEARCH * HTTP/1.1\r\n" +
                        "HOST: 239.255.255.250:1900\r\n" +
                        "MAN: \"ssdp:discover\"\r\n" +
                        "MX: 2\r\n" +
                        "ST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n")
                        .toByteArray(Charsets.US_ASCII)
                    repeat(3) {
                        socket.send(DatagramPacket(request, request.size, target, 1900))
                        Thread.sleep(350)
                    }
                    val end = System.currentTimeMillis() + 6500
                    val buffer = ByteArray(8192)
                    val seen = HashSet<String>()
                    while (System.currentTimeMillis() < end) {
                        try {
                            val packet = DatagramPacket(buffer, buffer.size)
                            socket.receive(packet)
                            val response = String(packet.data, 0, packet.length, Charsets.ISO_8859_1)
                            val location = Regex("(?im)^LOCATION:\\s*(.+)$")
                                .find(response)?.groupValues?.get(1)?.trim() ?: continue
                            if (!seen.add(location)) continue
                            val device = resolve(location) ?: continue
                            devices.add(device)
                            onUpdate(devices.toList())
                        } catch (_: java.net.SocketTimeoutException) { }
                    }
                }
            } catch (_: Exception) {
                // Discovery errors are surfaced by the UI timeout/status.
            } finally {
                try { multicastLock?.let { if (it.isHeld) it.release() } } catch (_: Exception) {}
                multicastLock = null
                onUpdate(devices.toList())
            }
        }
    }

    private fun resolve(location: String): DlnaReceiver? {
        return try {
        val url = URL(location)
        if (url.protocol != "http" || !isPrivate(url.host)) return null
        val xml = url.openConnection().apply {
            connectTimeout = 2500
            readTimeout = 2500
        }.getInputStream().bufferedReader().use { it.readText().take(512 * 1024) }
        val name = Regex("<friendlyName>(.*?)</friendlyName>", RegexOption.IGNORE_CASE)
            .find(xml)?.groupValues?.get(1)?.replace("&amp;", "&") ?: "DLNA screen"
        val serviceBlock = Regex("<service>[\\s\\S]*?</service>", RegexOption.IGNORE_CASE)
            .findAll(xml).firstOrNull { it.value.contains("AVTransport", true) }?.value ?: return null
        val path = Regex("<controlURL>(.*?)</controlURL>", RegexOption.IGNORE_CASE)
            .find(serviceBlock)?.groupValues?.get(1) ?: return null
        val control = URL(url, path)
        if (control.protocol != "http" || !isPrivate(control.host)) return null
        DlnaReceiver(name, url.host, control.toString())
        } catch (_: Exception) { null }
    }

    private fun isPrivate(host: String): Boolean = try {
        val a = InetAddress.getByName(host)
        a.isSiteLocalAddress || a.isLoopbackAddress
    } catch (_: Exception) { false }

    fun cast(uri: Uri, receiver: DlnaReceiver, onStatus: (String) -> Unit) {
        thread(name = "violet-dlna-cast", isDaemon = true) {
            try {
                selectedUri = uri
                mediaLength = context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1
                if (mediaLength <= 0) error("Couldn't read the video's file size.")
                mediaName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "video.mp4"
                mediaMime = context.contentResolver.getType(uri) ?: when {
                    mediaName.endsWith(".mkv", true) -> "video/x-matroska"
                    mediaName.endsWith(".avi", true) -> "video/x-msvideo"
                    mediaName.endsWith(".mov", true) -> "video/quicktime"
                    else -> "video/mp4"
                }
                onStatus("Preparing local video stream…")
                val ip = DatagramSocket().use { s ->
                    s.connect(InetAddress.getByName(receiver.host), 1900)
                    s.localAddress.hostAddress ?: error("Couldn't determine Wi-Fi address")
                }
                server?.close()
                server = ServerSocket(0).also { it.reuseAddress = true }
                serving = true
                val port = server!!.localPort
                mediaUrl = "http://$ip:$port/media"
                thread(name = "violet-media-http", isDaemon = true) { serveLoop() }
                onStatus("Sending video to ${receiver.name}…")
                val didl = """<DIDL-Lite xmlns="urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:upnp="urn:schemas-upnp-org:metadata-1-0/upnp/"><item id="0" parentID="0" restricted="1"><dc:title>${xml(mediaName)}</dc:title><upnp:class>object.item.videoItem</upnp:class><res protocolInfo="http-get:*:$mediaMime:*" size="$mediaLength">${mediaUrl}</res></item></DIDL-Lite>"""
                soap(receiver.controlUrl, "SetAVTransportURI",
                    "<CurrentURI>${xml(mediaUrl!!)}</CurrentURI><CurrentURIMetaData>${xml(didl)}</CurrentURIMetaData>")
                Thread.sleep(250)
                soap(receiver.controlUrl, "Play", "<Speed>1</Speed>")
                onStatus("Playback request sent. If the TV supports this format, it should start playing.")
            } catch (e: Exception) {
                onStatus("Cast failed: ${e.message ?: e.javaClass.simpleName}")
                stopServer()
            }
        }
    }

    private fun soap(control: String, action: String, args: String) {
        val conn = URL(control).openConnection() as java.net.HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 4000
            conn.readTimeout = 8000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
            conn.setRequestProperty("SOAPAction", "\"urn:schemas-upnp-org:service:AVTransport:1#$action\"")
            val body = """<?xml version="1.0" encoding="utf-8"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:$action xmlns:u="urn:schemas-upnp-org:service:AVTransport:1">$args</u:$action></s:Body></s:Envelope>"""
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code !in 200..299) {
                val detail = (conn.errorStream ?: conn.inputStream).bufferedReader().use { it.readText().take(500) }
                error("$action rejected by TV (HTTP $code): $detail")
            }
        } finally { conn.disconnect() }
    }

    private fun serveLoop() {
        while (serving) {
            try {
                val client = server?.accept() ?: break
                thread(name = "violet-http-client", isDaemon = true) { serve(client) }
            } catch (_: Exception) { if (serving) continue else break }
        }
    }

    private fun serve(client: Socket) {
        client.use { socket ->
            try {
                val input = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                val first = input.readLine() ?: return
                val headers = HashMap<String, String>()
                while (true) {
                    val line = input.readLine() ?: break
                    if (line.isEmpty()) break
                    val split = line.indexOf(':')
                    if (split > 0) headers[line.substring(0, split).trim().lowercase()] = line.substring(split + 1).trim()
                }
                val range = headers["range"]
                var start = 0L
                var end = mediaLength - 1
                var partial = false
                if (range != null && range.startsWith("bytes=")) {
                    val parts = range.removePrefix("bytes=").split("-", limit = 2)
                    start = parts[0].toLongOrNull() ?: 0L
                    end = parts.getOrNull(1)?.toLongOrNull() ?: end
                    end = end.coerceAtMost(mediaLength - 1)
                    partial = true
                }
                val length = (end - start + 1).coerceAtLeast(0)
                val out = socket.getOutputStream()
                val status = if (partial) "206 Partial Content" else "200 OK"
                val head = "HTTP/1.1 $status\r\nContent-Type: $mediaMime\r\nAccept-Ranges: bytes\r\nContent-Length: $length\r\n" +
                    (if (partial) "Content-Range: bytes $start-$end/$mediaLength\r\n" else "") +
                    "Connection: close\r\n\r\n"
                out.write(head.toByteArray(Charsets.US_ASCII))
                if (first.startsWith("HEAD")) return
                val pfd = context.contentResolver.openFileDescriptor(selectedUri!!, "r") ?: return
                pfd.use {
                    val file = RandomAccessFile("/proc/self/fd/${it.fd}", "r")
                    file.use { f ->
                        f.seek(start)
                        val buffer = ByteArray(64 * 1024)
                        var remaining = length
                        while (remaining > 0) {
                            val n = f.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                            if (n <= 0) break
                            out.write(buffer, 0, n)
                            remaining -= n
                        }
                    }
                }
            } catch (_: Exception) { }
        }
    }

    fun stopServer() {
        serving = false
        try { server?.close() } catch (_: Exception) {}
        server = null
    }

    private fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")
}
