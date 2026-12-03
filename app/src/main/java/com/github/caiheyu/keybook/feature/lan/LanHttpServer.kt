package com.github.caiheyu.keybook.feature.lan

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.SocketException
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket

internal data class LanHttpRequest(
    val method: String,
    val rawPath: String,
    val path: String,
    val queryParams: Map<String, String>,
    val headers: Map<String, String>,
    val body: ByteArray,
    val remoteIp: String,
) {
    fun header(name: String): String? = headers[name.lowercase(Locale.ROOT)]

    fun bearerToken(): String? {
        val auth = header("authorization") ?: return null
        return if (auth.startsWith("Bearer ", ignoreCase = true)) {
            auth.substring(7).trim()
        } else null
    }
}

internal sealed interface LanHttpResponse {
    data class Bytes(
        val status: Int,
        val statusText: String,
        val contentType: String,
        val body: ByteArray,
        val extraHeaders: Map<String, String> = emptyMap(),
    ) : LanHttpResponse

    data class Sse(
        val sessionId: String,
        val onConnected: suspend (SseClient) -> Unit = {},
    ) : LanHttpResponse
}

internal class SseClient(
    val sessionId: String,
    private val socket: SSLSocket,
    private val output: OutputStream,
) {
    @Volatile
    var closed: Boolean = false
        private set

    @Synchronized
    fun sendEvent(event: String, data: String): Boolean {
        if (closed) return false
        return try {
            val payload = buildString {
                append("event: ").append(event).append("\n")
                data.split("\n").forEach { line ->
                    append("data: ").append(line).append("\n")
                }
                append("\n")
            }
            output.write(payload.toByteArray(Charsets.UTF_8))
            output.flush()
            true
        } catch (_: IOException) {
            close()
            false
        }
    }

    @Synchronized
    fun sendComment(comment: String): Boolean {
        if (closed) return false
        return try {
            output.write(": $comment\n\n".toByteArray(Charsets.UTF_8))
            output.flush()
            true
        } catch (_: IOException) {
            close()
            false
        }
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        runCatching { output.close() }
        runCatching { socket.close() }
    }
}

internal class LanSseHub {
    private val clients = CopyOnWriteArrayList<SseClient>()

    fun register(client: SseClient) {
        clients.add(client)
    }

    fun unregister(client: SseClient) {
        clients.remove(client)
        client.close()
    }

    fun broadcast(event: String, data: String) {
        clients.forEach { client ->
            if (!client.sendEvent(event, data)) {
                clients.remove(client)
            }
        }
    }

    fun closeSessionsOtherThan(activeSessionId: String?) {
        clients.forEach { client ->
            if (client.sessionId != activeSessionId) {
                client.sendEvent("session_revoked", """{"reason":"replaced"}""")
                clients.remove(client)
                client.close()
            }
        }
    }

    fun closeAll(reason: String = "stopped") {
        clients.forEach { client ->
            client.sendEvent("session_revoked", """{"reason":"$reason"}""")
            client.close()
        }
        clients.clear()
    }
}

internal class LanHttpServer(
    private val bindAddress: InetAddress,
    private val preferredPort: Int,
    private val sslContext: SSLContext,
    private val sseHub: LanSseHub,
    private val handler: suspend (LanHttpRequest) -> LanHttpResponse,
    private val additionalBindAddresses: List<InetAddress> = emptyList(),
) {
    private var serverSockets: List<SSLServerSocket> = emptyList()
    private var scope: CoroutineScope? = null
    private var acceptJobs: List<Job> = emptyList()

    var boundPort: Int = 0
        private set

    fun start(): Int {
        val sockets = bindFirstAvailablePort()
        serverSockets = sockets
        boundPort = sockets.first().localPort
        val serverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = serverScope
        acceptJobs = sockets.map { socket ->
            serverScope.launch {
                while (isActive && !socket.isClosed) {
                    val clientSocket = try {
                        socket.accept() as SSLSocket
                    } catch (_: SocketException) {
                        break
                    } catch (_: IOException) {
                        if (socket.isClosed) break
                        continue
                    }
                    launch {
                        handleConnection(clientSocket)
                    }
                }
            }
        }
        return boundPort
    }

    fun stop() {
        sseHub.closeAll("stopped")
        serverSockets.forEach { socket -> runCatching { socket.close() } }
        serverSockets = emptyList()
        acceptJobs.forEach { it.cancel() }
        acceptJobs = emptyList()
        scope?.cancel()
        scope = null
        boundPort = 0
    }

    private fun bindFirstAvailablePort(): List<SSLServerSocket> {
        val targets = (listOf(bindAddress) + additionalBindAddresses)
            .distinctBy { it.hostAddress }
        bindTargetsOnSamePort(targets)?.let { return it }
        if (targets.size > 1) {
            bindTargetsOnSamePort(listOf(bindAddress))?.let { return it }
        }
        throw IOException("无法绑定可用端口")
    }

    private fun bindTargetsOnSamePort(targets: List<InetAddress>): List<SSLServerSocket>? {
        val factory = sslContext.serverSocketFactory
        val maxPort = (preferredPort + PORT_FALLBACK_RANGE).coerceAtMost(65535)
        for (candidate in preferredPort..maxPort) {
            val opened = ArrayList<SSLServerSocket>(targets.size)
            var failed = false
            for (address in targets) {
                try {
                    val socket = factory.createServerSocket(candidate, 50, address) as SSLServerSocket
                    socket.enabledProtocols = socket.supportedProtocols.filter {
                        it == "TLSv1.3" || it == "TLSv1.2"
                    }.toTypedArray().ifEmpty { socket.enabledProtocols }
                    opened.add(socket)
                } catch (_: IOException) {
                    failed = true
                    break
                }
            }
            if (!failed && opened.isNotEmpty()) {
                return opened
            }
            opened.forEach { runCatching { it.close() } }
        }
        return null
    }

    private suspend fun handleConnection(socket: SSLSocket) {
        var keepOpenForSse = false
        try {
            socket.soTimeout = READ_TIMEOUT_MILLIS
            socket.startHandshake()
            val input = BufferedInputStream(socket.inputStream, 8192)
            val output = socket.outputStream
            val remoteIp = socket.inetAddress?.hostAddress.orEmpty()

            val request = try {
                parseHttpRequest(input, remoteIp)
            } catch (error: RequestTooLargeException) {
                writeResponse(output, jsonError(413, "Payload Too Large", error.message ?: "请求体过大"))
                return
            } catch (error: MalformedRequestException) {
                writeResponse(output, jsonError(400, "Bad Request", error.message ?: "无效请求"))
                return
            } ?: return

            val response = try {
                handler(request)
            } catch (error: CancellationException) {
                throw error
            } catch (error: IllegalArgumentException) {
                jsonError(400, "Bad Request", error.message ?: "参数无效")
            } catch (error: Exception) {
                jsonError(500, "Internal Server Error", error.message ?: "服务内部错误")
            }

            when (response) {
                is LanHttpResponse.Bytes -> writeResponse(output, response)
                is LanHttpResponse.Sse -> {
                    keepOpenForSse = true
                    socket.soTimeout = 0
                    writeSseHeaders(output)
                    val client = SseClient(response.sessionId, socket, output)
                    sseHub.register(client)
                    try {
                        response.onConnected(client)
                        client.sendEvent("connected", """{"ok":true}""")
                        while (!client.closed && !socket.isClosed) {
                            delay(SSE_HEARTBEAT_MILLIS)
                            if (!client.sendComment("ping")) break
                        }
                    } finally {
                        sseHub.unregister(client)
                    }
                }
            }
        } catch (_: IOException) {
            // Client closed connection or TLS handshake aborted (e.g. browser cert warning).
        } finally {
            if (!keepOpenForSse) {
                runCatching { socket.close() }
            }
        }
    }

    private fun parseHttpRequest(input: InputStream, remoteIp: String): LanHttpRequest? {
        val requestLine = readLineCrlf(input, MAX_HEADER_LINE_BYTES) ?: return null
        if (requestLine.isEmpty()) return null
        val parts = requestLine.split(' ')
        if (parts.size < 3) throw MalformedRequestException("请求行格式无效")
        val method = parts[0].uppercase(Locale.ROOT)
        val rawTarget = parts[1]

        val headers = LinkedHashMap<String, String>()
        var headerCount = 0
        while (true) {
            val line = readLineCrlf(input, MAX_HEADER_LINE_BYTES) ?: break
            if (line.isEmpty()) break
            headerCount += 1
            if (headerCount > MAX_HEADERS) throw MalformedRequestException("请求头过多")
            val colon = line.indexOf(':')
            if (colon <= 0) throw MalformedRequestException("请求头格式无效")
            val key = line.substring(0, colon).trim().lowercase(Locale.ROOT)
            val value = line.substring(colon + 1).trim()
            headers[key] = value
        }

        val qIndex = rawTarget.indexOf('?')
        val pathPart = if (qIndex >= 0) rawTarget.substring(0, qIndex) else rawTarget
        val queryPart = if (qIndex >= 0) rawTarget.substring(qIndex + 1) else ""
        val decodedPath = urlDecode(pathPart)
        val queryParams = parseQuery(queryPart)

        val maxBody = if (
            decodedPath.startsWith("/api/transfer/") ||
            decodedPath.startsWith("/api/icons/")
        ) MAX_UPLOAD_BODY_BYTES else MAX_DEFAULT_BODY_BYTES

        val body = when {
            headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true ->
                readChunkedBody(input, maxBody)
            else -> {
                val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
                if (contentLength < 0) throw MalformedRequestException("Content-Length 无效")
                if (contentLength > maxBody) throw RequestTooLargeException("请求体超过允许大小")
                if (contentLength == 0) ByteArray(0) else readExact(input, contentLength)
            }
        }

        return LanHttpRequest(
            method = method,
            rawPath = rawTarget,
            path = decodedPath,
            queryParams = queryParams,
            headers = headers,
            body = body,
            remoteIp = remoteIp,
        )
    }

    private fun readLineCrlf(input: InputStream, maxBytes: Int): String? {
        val out = ByteArrayOutputStream()
        var prevCr = false
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (out.size() == 0) null else out.toString(Charsets.UTF_8.name())
            }
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val end = if (prevCr && bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) {
                    bytes.size - 1
                } else bytes.size
                return String(bytes, 0, end, Charsets.UTF_8)
            }
            prevCr = b == '\r'.code
            out.write(b)
            if (out.size() > maxBytes) throw MalformedRequestException("请求头行过长")
        }
    }

    private fun readExact(input: InputStream, length: Int): ByteArray {
        val buffer = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buffer, offset, length - offset)
            if (read < 0) throw MalformedRequestException("请求体不完整")
            offset += read
        }
        return buffer
    }

    private fun readChunkedBody(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        while (true) {
            val sizeLine = readLineCrlf(input, 256) ?: throw MalformedRequestException("分块请求不完整")
            val chunkSize = sizeLine.substringBefore(';').trim().toIntOrNull(16)
                ?: throw MalformedRequestException("分块长度无效")
            if (chunkSize < 0) throw MalformedRequestException("分块长度无效")
            if (chunkSize == 0) {
                // Consume trailing empty line after final 0-size chunk
                readLineCrlf(input, 256)
                break
            }
            if (out.size() + chunkSize > maxBytes) throw RequestTooLargeException("请求体超过允许大小")
            out.write(readExact(input, chunkSize))
            readLineCrlf(input, 16) // CRLF after chunk
        }
        return out.toByteArray()
    }

    private fun writeResponse(output: OutputStream, response: LanHttpResponse.Bytes) {
        val headerText = buildString {
            append("HTTP/1.1 ").append(response.status).append(' ').append(response.statusText).append("\r\n")
            append("Content-Type: ").append(response.contentType).append("\r\n")
            append("Content-Length: ").append(response.body.size).append("\r\n")
            append("Connection: close\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("X-Frame-Options: DENY\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            response.extraHeaders.forEach { (k, v) ->
                append(k).append(": ").append(v).append("\r\n")
            }
            append("\r\n")
        }
        output.write(headerText.toByteArray(Charsets.UTF_8))
        if (response.body.isNotEmpty()) {
            output.write(response.body)
        }
        output.flush()
    }

    private fun writeSseHeaders(output: OutputStream) {
        val headerText = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/event-stream; charset=utf-8\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: keep-alive\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("X-Frame-Options: DENY\r\n")
            append("\r\n")
        }
        output.write(headerText.toByteArray(Charsets.UTF_8))
        output.flush()
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        query.split('&').forEach { pair ->
            if (pair.isEmpty()) return@forEach
            val idx = pair.indexOf('=')
            if (idx < 0) {
                result[urlDecode(pair)] = ""
            } else {
                result[urlDecode(pair.substring(0, idx))] = urlDecode(pair.substring(idx + 1))
            }
        }
        return result
    }

    private fun urlDecode(value: String): String =
        runCatching { URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrDefault(value)

    private class RequestTooLargeException(message: String) : Exception(message)
    private class MalformedRequestException(message: String) : Exception(message)

    companion object {
        private const val PORT_FALLBACK_RANGE = 20
        private const val READ_TIMEOUT_MILLIS = 30_000
        private const val SSE_HEARTBEAT_MILLIS = 15_000L
        private const val MAX_HEADER_LINE_BYTES = 8 * 1024
        private const val MAX_HEADERS = 100
        private const val MAX_DEFAULT_BODY_BYTES = 2 * 1024 * 1024
        private const val MAX_UPLOAD_BODY_BYTES = 33 * 1024 * 1024

        internal fun jsonResponse(status: Int, statusText: String, jsonBody: String): LanHttpResponse.Bytes =
            LanHttpResponse.Bytes(
                status = status,
                statusText = statusText,
                contentType = "application/json; charset=utf-8",
                body = jsonBody.toByteArray(Charsets.UTF_8),
                extraHeaders = mapOf("Cache-Control" to "no-store"),
            )

        internal fun jsonError(status: Int, statusText: String, message: String): LanHttpResponse.Bytes {
            val escaped = message
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "")
            return jsonResponse(status, statusText, """{"error":"$escaped"}""")
        }
    }
}
