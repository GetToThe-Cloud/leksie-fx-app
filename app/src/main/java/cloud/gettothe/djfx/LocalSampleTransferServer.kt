package cloud.gettothe.djfx

import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom

internal data class SampleTransferState(
    val starting: Boolean = false,
    val running: Boolean = false,
    val url: String? = null,
    val uploadedFiles: Int = 0,
    val lastUploadedName: String? = null,
    val error: String? = null,
    val expired: Boolean = false,
)

internal class LocalSampleTransferServer(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private val connectivity =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val resolver = appContext.contentResolver
    private val lock = Any()
    private val mutableState = MutableStateFlow(SampleTransferState())
    val state: StateFlow<SampleTransferState> = mutableState.asStateFlow()

    @Volatile private var generation = 0
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var activeClient: Socket? = null
    private var worker: Thread? = null

    fun start() {
        synchronized(lock) {
            if (mutableState.value.starting || mutableState.value.running) return
            val sessionGeneration = ++generation
            mutableState.value = SampleTransferState(starting = true)
            worker = Thread({ runSession(sessionGeneration) }, "BeatFlux sample transfer").apply { start() }
        }
    }

    fun stop() {
        synchronized(lock) {
            generation += 1
            serverSocket?.close()
            serverSocket = null
            activeClient?.close()
            activeClient = null
            worker?.interrupt()
            worker = null
            mutableState.value = SampleTransferState()
        }
    }

    override fun close() = stop()

    private fun runSession(sessionGeneration: Int) {
        var boundSocket: ServerSocket? = null
        try {
            val address = activeWifiIpv4()
                ?: throw IllegalStateException("Connect the tablet to Wi-Fi, then start transfer again.")
            val listener = ServerSocket()
            listener.reuseAddress = false
            listener.bind(InetSocketAddress(address, 0), 4)
            listener.soTimeout = 1_000
            boundSocket = listener
            synchronized(lock) {
                if (sessionGeneration != generation) {
                    listener.close()
                    return
                }
                serverSocket = listener
            }

            val token = randomToken()
            val deadline = SystemClock.elapsedRealtime() + SampleTransferRules.SESSION_DURATION_MS
            val url = "http://${address.hostAddress}:${listener.localPort}/${token}/"
            publish(sessionGeneration, SampleTransferState(running = true, url = url))
            var uploaded = 0

            while (sessionGeneration == generation &&
                SystemClock.elapsedRealtime() < deadline &&
                uploaded < SampleTransferRules.MAX_FILES_PER_SESSION
            ) {
                val client = try {
                    listener.accept()
                } catch (_: java.net.SocketTimeoutException) {
                    continue
                } catch (failure: SocketException) {
                    if (sessionGeneration == generation) throw failure
                    break
                }

                activeClient = client
                client.use { socket ->
                    socket.soTimeout = 120_000
                    try {
                        handleRequest(
                            socket, token, deadline,
                            isActive = { sessionGeneration == generation },
                            onUpload = { name ->
                                uploaded += 1
                                val stillOpen = uploaded < SampleTransferRules.MAX_FILES_PER_SESSION &&
                                    SystemClock.elapsedRealtime() < deadline
                                publish(sessionGeneration, SampleTransferState(
                                    running = stillOpen,
                                    url = if (stillOpen) url else null,
                                    uploadedFiles = uploaded,
                                    lastUploadedName = name,
                                    expired = !stillOpen,
                                ))
                            },
                        )
                    } catch (failure: Exception) {
                        if (sessionGeneration == generation) {
                            publish(sessionGeneration, mutableState.value.copy(
                                error = failure.message ?: "Upload failed. Try the file again.",
                            ))
                        }
                        runCatching { writeResponse(socket.getOutputStream(), 400, "Upload failed.") }
                    } finally {
                        if (activeClient === socket) activeClient = null
                    }
                }
            }

            if (sessionGeneration == generation) {
                val current = mutableState.value
                if (current.running || current.starting) {
                    publish(sessionGeneration, current.copy(
                        running = false,
                        url = null,
                        expired = true,
                        error = if (uploaded >= SampleTransferRules.MAX_FILES_PER_SESSION) {
                            "This session reached the 16-file limit. Start a new transfer for more files."
                        } else {
                            "This transfer link expired. Start a new session to continue."
                        },
                    ))
                }
            }
        } catch (failure: Exception) {
            if (sessionGeneration == generation) {
                publish(sessionGeneration, SampleTransferState(
                    error = failure.message ?: "Could not start the local transfer server.",
                ))
            }
        } finally {
            runCatching { boundSocket?.close() }
            synchronized(lock) {
                if (serverSocket === boundSocket) serverSocket = null
                if (sessionGeneration == generation) worker = null
            }
        }
    }

    private fun handleRequest(
        socket: Socket,
        token: String,
        deadline: Long,
        isActive: () -> Boolean,
        onUpload: (String) -> Unit,
    ) {
        val input = BufferedInputStream(socket.getInputStream())
        val output = socket.getOutputStream()
        val requestLine = readLine(input, 8_192) ?: return
        val requestParts = requestLine.split(' ', limit = 3)
        if (requestParts.size < 2) {
            writeResponse(output, 400, "Malformed HTTP request.")
            return
        }

        val headers = mutableMapOf<String, String>()
        var totalHeaderBytes = 0
        while (true) {
            val line = readLine(input, 8_192) ?: throw IOException("Incomplete HTTP headers.")
            totalHeaderBytes += line.length
            if (totalHeaderBytes > 16_384) throw IOException("HTTP headers are too large.")
            if (line.isEmpty()) break
            val separator = line.indexOf(':')
            if (separator <= 0) throw IOException("Malformed HTTP header.")
            headers[line.substring(0, separator).trim().lowercase()] = line.substring(separator + 1).trim()
        }

        val method = requestParts[0]
        val target = requestParts[1]
        val path = target.substringBefore('?')
        if (method == "GET" && path == "/${token}/") {
            writeResponse(output, 200, UPLOAD_PAGE, "text/html; charset=utf-8")
            return
        }
        if (method != "PUT" || path != "/${token}/upload") {
            writeResponse(output, 404, "Not found.")
            return
        }
        if (headers["transfer-encoding"]?.equals("chunked", ignoreCase = true) == true) {
            writeResponse(output, 411, "A content length is required.")
            return
        }
        val contentLength = headers["content-length"]?.toLongOrNull()
        if (contentLength == null || contentLength <= 0L) {
            writeResponse(output, 411, "A non-empty file is required.")
            return
        }
        if (contentLength > SampleTransferRules.MAX_FILE_BYTES) {
            writeResponse(output, 413, "Each file must be 8 MiB or smaller.")
            return
        }

        val encodedName = target.substringAfter('?', "")
            .split('&')
            .firstOrNull { it.startsWith("name=") }
            ?.substringAfter('=')
            ?: ""
        val requestedName = try {
            URLDecoder.decode(encodedName, StandardCharsets.UTF_8.name())
        } catch (_: IllegalArgumentException) {
            ""
        }
        val filename = SampleTransferRules.safeFilename(requestedName)
        if (filename == null) {
            writeResponse(output, 415, "Choose WAV, MP3, M4A, AAC, OGG or FLAC audio.")
            return
        }

        saveFile(filename, SampleTransferRules.mimeType(filename), input, contentLength, isActive, deadline)
        onUpload(filename)
        writeResponse(output, 201, "Saved $filename to Music/BeatFlux. Load it from the pad editor.")
    }

    private fun saveFile(
        filename: String,
        mimeType: String,
        input: InputStream,
        contentLength: Long,
        isActive: () -> Boolean,
        deadline: Long,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, filename)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/BeatFlux")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Android could not create the Music/BeatFlux file.")
            try {
                resolver.openOutputStream(uri, "w")?.use { output ->
                    copyExactly(input, output, contentLength, isActive, deadline)
                } ?: throw IOException("Android could not open the saved audio file.")
                resolver.update(uri, ContentValues().apply {
                    put(MediaStore.Audio.Media.IS_PENDING, 0)
                }, null, null)
            } catch (failure: Exception) {
                resolver.delete(uri, null, null)
                throw failure
            }
        } else {
            val musicDirectory = appContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
                ?: appContext.filesDir
            val directory = File(musicDirectory, "BeatFlux")
            if (!directory.exists() && !directory.mkdirs()) {
                throw IOException("Android could not create the BeatFlux music folder.")
            }
            FileOutputStream(uniqueFile(directory, filename)).use { output ->
                copyExactly(input, output, contentLength, isActive, deadline)
            }
        }
    }

    private fun uniqueFile(directory: File, filename: String): File {
        val base = filename.substringBeforeLast('.', filename)
        val extension = filename.substringAfterLast('.', "")
        var candidate = File(directory, filename)
        var suffix = 2
        while (candidate.exists()) {
            val nextName = if (extension.isBlank()) "$base ($suffix)" else "$base ($suffix).$extension"
            candidate = File(directory, nextName)
            suffix += 1
        }
        return candidate
    }

    private fun copyExactly(
        input: InputStream,
        output: java.io.OutputStream,
        expectedBytes: Long,
        isActive: () -> Boolean,
        deadline: Long,
    ) {
        val buffer = ByteArray(32 * 1024)
        var remaining = expectedBytes
        while (remaining > 0) {
            if (!isActive()) throw IOException("Transfer stopped.")
            if (SystemClock.elapsedRealtime() >= deadline) throw IOException("Transfer link expired.")
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read < 0) throw IOException("The uploaded file ended before it finished copying.")
            if (read == 0) continue
            output.write(buffer, 0, read)
            remaining -= read
        }
        output.flush()
    }

    private fun activeWifiIpv4(): Inet4Address? {
        val active = connectivity.activeNetwork ?: return null
        val capabilities = connectivity.getNetworkCapabilities(active) ?: return null
        if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return null
        return connectivity.getLinkProperties(active)?.linkAddresses.orEmpty()
            .asSequence()
            .map { it.address }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isAnyLocalAddress && !it.isLoopbackAddress && !it.isLinkLocalAddress }
    }

    private fun publish(sessionGeneration: Int, state: SampleTransferState) {
        if (sessionGeneration == generation) mutableState.value = state
    }

    private fun randomToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun readLine(input: InputStream, maxBytes: Int): String? {
        val bytes = ByteArrayOutputStream()
        while (true) {
            val value = input.read()
            if (value < 0) {
                return if (bytes.size() == 0) null
                else String(bytes.toByteArray(), StandardCharsets.US_ASCII)
            }
            if (value == '\n'.code) break
            if (value != '\r'.code) {
                bytes.write(value)
                if (bytes.size() > maxBytes) throw IOException("HTTP line is too long.")
            }
        }
        return String(bytes.toByteArray(), StandardCharsets.US_ASCII)
    }

    private fun writeResponse(
        output: java.io.OutputStream,
        status: Int,
        body: String,
        contentType: String = "text/plain; charset=utf-8",
    ) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val statusText = when (status) {
            200 -> "OK"
            201 -> "Created"
            400 -> "Bad Request"
            404 -> "Not Found"
            411 -> "Length Required"
            413 -> "Payload Too Large"
            415 -> "Unsupported Media Type"
            else -> "Error"
        }
        val headers = "HTTP/1.1 $status $statusText\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Cache-Control: no-store\r\n" +
            "Connection: close\r\n\r\n"
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        output.write(bytes)
        output.flush()
    }

    private companion object {
        const val UPLOAD_PAGE = """
<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>BeatFlux Sample Transfer</title><style>
:root{color-scheme:dark;font:16px system-ui,sans-serif;background:#0f1115;color:#f1f5f9}
body{max-width:760px;margin:6vh auto;padding:24px}main{background:#1a1e27;border:1px solid #2a303c;border-radius:20px;padding:clamp(20px,5vw,40px)}
h1{margin-top:0;font-size:clamp(24px,5vw,36px)}p{color:#c1cbd6;line-height:1.55}
#drop{border:2px dashed #00c9a7;border-radius:14px;padding:36px 20px;text-align:center;margin:24px 0}
#drop.active{background:#00c9a722}button{min-height:52px;padding:0 20px;border:0;border-radius:12px;background:#00e5c0;color:#07110f;font-size:16px;font-weight:800}
small{display:block;color:#94a3b8;margin-top:18px}li{margin:12px 0;overflow-wrap:anywhere}
</style></head><body><main>
<h1>BeatFlux · Sample Transfer</h1>
<p>Choose audio files or drag them here. Files are sent directly to the BeatFlux app on this Wi-Fi network.</p>
<div id="drop"><button id="choose" type="button">CHOOSE AUDIO FILES</button><input id="files" type="file" accept=".wav,.mp3,.m4a,.aac,.ogg,.flac,audio/*" multiple hidden><p>or drop files in this box</p></div>
<ol id="results"></ol>
<small>WAV, MP3, M4A, AAC, OGG or FLAC · up to 8 MiB each · 16 files per session</small>
<script>
const input=document.getElementById('files'),drop=document.getElementById('drop'),results=document.getElementById('results');
document.getElementById('choose').addEventListener('click',()=>input.click());
input.addEventListener('change',()=>sendFiles(input.files));
for(const event of ['dragenter','dragover'])drop.addEventListener(event,e=>{e.preventDefault();drop.classList.add('active')});
for(const event of ['dragleave','drop'])drop.addEventListener(event,e=>{e.preventDefault();drop.classList.remove('active')});
drop.addEventListener('drop',e=>sendFiles(e.dataTransfer.files));
async function sendFiles(files){
 for(const file of files){
  const item=document.createElement('li');item.textContent=file.name+' — waiting';results.appendChild(item);
  if(file.size===0||file.size>8*1024*1024){item.textContent=file.name+' — skipped (file must be 1 byte to 8 MiB)';continue}
  await new Promise(resolve=>{
   const request=new XMLHttpRequest();
   request.open('PUT',location.pathname+'upload?name='+encodeURIComponent(file.name));
   request.setRequestHeader('Content-Type','application/octet-stream');
   request.upload.onprogress=e=>{if(e.lengthComputable)item.textContent=file.name+' — '+Math.round(e.loaded/e.total*100)+'%'}
   request.onload=()=>{item.textContent=file.name+' — '+(request.status>=200&&request.status<300?'saved':'failed: '+request.responseText);resolve()};
   request.onerror=()=>{item.textContent=file.name+' — connection failed';resolve()};
   request.send(file);
  });
 }
}
</script></main></body></html>
"""
    }
}
