package com.example.network

import com.example.model.AudiobookItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class DownloadServerStatus(
    val isRunning: Boolean = false,
    val port: Int = 8765,
    val localLoopbackBaseUrl: String = "http://127.0.0.1:8765",
    val lanBaseUrl: String = "http://127.0.0.1:8765"
)

/**
 * Built-in zero-quota HTTP/1.1 download server exposing external MP3 download links
 * (with byte-range resume support and Content-Disposition attachment headers)
 * for browsers, download managers, and devices on the local network.
 */
class LocalHttpDownloadServer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private val catalog = ConcurrentHashMap<String, AudiobookItem>()

    private val _status = MutableStateFlow(DownloadServerStatus())
    val status: StateFlow<DownloadServerStatus> = _status.asStateFlow()

    fun updateCatalog(items: List<AudiobookItem>) {
        catalog.clear()
        items.forEach { item ->
            catalog[item.id] = item
        }
    }

    fun startIfNeeded() {
        if (serverSocket != null && serverSocket?.isClosed == false) return
        scope.launch {
            val socket = bindAvailablePort() ?: return@launch
            serverSocket = socket
            val port = socket.localPort
            val lanIp = findLanIpv4Address() ?: "127.0.0.1"
            _status.value = DownloadServerStatus(
                isRunning = true,
                port = port,
                localLoopbackBaseUrl = "http://127.0.0.1:$port",
                lanBaseUrl = "http://$lanIp:$port"
            )

            while (!socket.isClosed) {
                try {
                    val client = socket.accept()
                    launch { handleClient(client) }
                } catch (_: Exception) {
                    if (socket.isClosed) break
                }
            }
        }
    }

    fun buildExternalDownloadUrl(item: AudiobookItem, preferLan: Boolean = false): String {
        val s = _status.value
        val base = if (preferLan) s.lanBaseUrl else s.localLoopbackBaseUrl
        return "$base/download/${item.id}/${item.externalPathSegment}"
    }

    fun buildCatalogPageUrl(preferLan: Boolean = false): String {
        val s = _status.value
        return if (preferLan) s.lanBaseUrl else s.localLoopbackBaseUrl
    }

    private fun bindAvailablePort(): ServerSocket? {
        for (port in 8765..8785) {
            try {
                return ServerSocket(port)
            } catch (_: Exception) {
            }
        }
        return try {
            ServerSocket(0)
        } catch (_: Exception) {
            null
        }
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            sock.soTimeout = 15_000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            val out = sock.getOutputStream()

            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val rawPath = parts[1].substringBefore("?")

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] =
                        line.substring(colon + 1).trim()
                }
            }

            if (method != "GET" && method != "HEAD") {
                sendText(out, 405, "Method Not Allowed", "text/plain", "Method Not Allowed")
                return
            }

            when {
                rawPath == "/" || rawPath == "/index.html" -> {
                    val html = buildCatalogHtml()
                    sendText(out, 200, "OK", "text/html; charset=utf-8", html)
                }
                rawPath.startsWith("/download/") -> {
                    val segments = rawPath.removePrefix("/download/").split("/")
                    val id = URLDecoder.decode(segments.firstOrNull().orEmpty(), "UTF-8")
                    val item = catalog[id]
                    val file = item?.let { File(it.localFilePath) }
                    if (item == null || file == null || !file.exists()) {
                        sendText(out, 404, "Not Found", "text/plain; charset=utf-8", "Livre audio introuvable.")
                        return
                    }
                    streamMp3File(out, file, item.externalPathSegment, headers["range"], headOnly = method == "HEAD")
                }
                else -> {
                    sendText(out, 404, "Not Found", "text/plain; charset=utf-8", "Ressource introuvable.")
                }
            }
        }
    }

    private fun streamMp3File(
        out: OutputStream,
        file: File,
        downloadName: String,
        rangeHeader: String?,
        headOnly: Boolean
    ) {
        val totalLen = file.length()
        var start = 0L
        var end = (totalLen - 1).coerceAtLeast(0L)
        var isPartial = false

        if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
            val spec = rangeHeader.removePrefix("bytes=").trim()
            val bounds = spec.split("-")
            val parsedStart = bounds.getOrNull(0)?.toLongOrNull()
            val parsedEnd = bounds.getOrNull(1)?.toLongOrNull()
            if (parsedStart != null) {
                start = parsedStart.coerceIn(0L, (totalLen - 1).coerceAtLeast(0L))
                end = (parsedEnd ?: (totalLen - 1)).coerceIn(start, (totalLen - 1).coerceAtLeast(0L))
                isPartial = true
            }
        }

        val contentLen = if (totalLen == 0L) 0L else (end - start + 1)
        val encodedName = URLEncoder.encode(downloadName, "UTF-8").replace("+", "%20")
        val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
        val headerBuilder = StringBuilder()
            .append("$statusLine\r\n")
            .append("Content-Type: audio/mpeg\r\n")
            .append("Accept-Ranges: bytes\r\n")
            .append("Content-Length: $contentLen\r\n")
            .append("Content-Disposition: attachment; filename=\"$downloadName\"; filename*=UTF-8''$encodedName\r\n")
            .append("Cache-Control: no-cache\r\n")
            .append("Connection: close\r\n")
        if (isPartial) {
            headerBuilder.append("Content-Range: bytes $start-$end/$totalLen\r\n")
        }
        headerBuilder.append("\r\n")

        out.write(headerBuilder.toString().toByteArray(Charsets.US_ASCII))
        if (!headOnly && contentLen > 0) {
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(start)
                val buffer = ByteArray(32 * 1024)
                var remaining = contentLen
                while (remaining > 0) {
                    val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                    val read = raf.read(buffer, 0, toRead)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    remaining -= read
                }
            }
        }
        out.flush()
    }

    private fun buildCatalogHtml(): String {
        val itemsHtml = if (catalog.isEmpty()) {
            "<p>Aucun livre audio MP3 généré pour le moment.</p>"
        } else {
            catalog.values.sortedByDescending { it.createdAtEpochMs }.joinToString("\n") { item ->
                val mb = String.format(java.util.Locale.US, "%.2f Mo", item.fileSizeBytes / (1024.0 * 1024.0))
                val sec = item.durationMs / 1000
                """
                <div class="card">
                  <h3>${escapeHtml(item.title)}</h3>
                  <p>${escapeHtml(item.author)} • ${sec}s • ${item.bitrateKbps} kbps MP3 • $mb</p>
                  <p>Voix Femme: ${item.femaleTurnCount} • Voix Homme: ${item.maleTurnCount} • Sans effets / Sans bruits</p>
                  <a class="btn" href="/download/${item.id}/${item.externalPathSegment}" download>Télécharger le livre audio (.mp3)</a>
                </div>
                """.trimIndent()
            }
        }
        return """
        <!DOCTYPE html>
        <html lang="fr">
        <head>
          <meta charset="utf-8"/>
          <meta name="viewport" content="width=device-width,initial-scale=1"/>
          <title>VoxLivre • Téléchargement Externe MP3</title>
          <style>
            body{font-family:system-ui,-apple-system,sans-serif;background:#0E1015;color:#F5F3EE;max-width:680px;margin:32px auto;padding:0 16px;}
            h1{color:#F2B84B;font-size:26px;}
            .badge{display:inline-block;background:#0E3326;color:#34D399;padding:4px 10px;border-radius:999px;font-size:12px;margin-bottom:18px;}
            .card{background:#171B24;border:1px solid #2E364B;border-radius:16px;padding:18px;margin:14px 0;}
            .btn{display:inline-block;background:#F2B84B;color:#0E1015;font-weight:700;text-decoration:none;padding:10px 16px;border-radius:10px;margin-top:8px;}
          </style>
        </head>
        <body>
          <h1>VoxLivre • Téléchargement Externe</h1>
          <div class="badge">Illimité • 0 Quota • MP3 Voix Pures</div>
          $itemsHtml
        </body>
        </html>
        """.trimIndent()
    }

    private fun sendText(
        out: OutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: String
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $code $reason\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    private fun escapeHtml(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

    private fun findLanIpv4Address(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val addrs = intf.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun stop() {
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        _status.value = DownloadServerStatus(isRunning = false)
    }
}
