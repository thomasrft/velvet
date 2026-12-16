package io.freeflix.tv.player

import io.freeflix.tv.data.api.StremioJson
import io.freeflix.tv.data.prefs.SubtitleBackgroundStyle
import io.freeflix.tv.data.prefs.SubtitleStyleConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

enum class DesktopPlayerKind(val displayName: String, val supportsIpc: Boolean) {
    MPV("mpv", supportsIpc = true),
    IINA("IINA", supportsIpc = false),
    VLC("VLC", supportsIpc = false),
    FFPLAY("FFplay", supportsIpc = false)
}

data class DetectedDesktopPlayer(
    val kind: DesktopPlayerKind,
    val executablePath: String
)

data class DesktopLaunchRequest(
    val streamUrl: String,
    val title: String,
    val headers: Map<String, String> = emptyMap(),
    val subtitlePath: String? = null,
    val startSeconds: Long = 0L,
    val preferredAudioLang: String = "eng,en",
    val preferredSubLang: String? = "fre,fra,fr",
    val ipcSocketPath: String? = null,
    val subtitleStyle: SubtitleStyleConfig = SubtitleStyleConfig(),
    val initialSubtitleDelaySeconds: Double = 0.0
)

data class MpvPlaybackStatus(
    val isPaused: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

object DesktopMediaLauncher {

    fun detectPlayer(osName: String = System.getProperty("os.name").orEmpty()): DetectedDesktopPlayer? {
        val lowerOs = osName.lowercase(Locale.ROOT)
        val isMac = lowerOs.contains("mac")
        val isWin = lowerOs.contains("win")

        val candidates: List<Pair<DesktopPlayerKind, List<String>>> = when {
            isMac -> listOf(
                DesktopPlayerKind.MPV to listOf(
                    "/opt/homebrew/bin/mpv",
                    "/usr/local/bin/mpv",
                    "/Applications/mpv.app/Contents/MacOS/mpv",
                    "mpv"
                ),
                DesktopPlayerKind.IINA to listOf(
                    "/Applications/IINA.app/Contents/MacOS/iina-cli",
                    "/opt/homebrew/bin/iina-cli",
                    "iina-cli"
                ),
                DesktopPlayerKind.VLC to listOf(
                    "/Applications/VLC.app/Contents/MacOS/VLC",
                    "/opt/homebrew/bin/vlc",
                    "vlc"
                ),
                DesktopPlayerKind.FFPLAY to listOf(
                    "/opt/homebrew/bin/ffplay",
                    "/usr/local/bin/ffplay",
                    "ffplay"
                )
            )

            isWin -> listOf(
                DesktopPlayerKind.MPV to listOf("mpv.exe", "mpv", "C:\\Program Files\\mpv\\mpv.exe"),
                DesktopPlayerKind.VLC to listOf(
                    "C:\\Program Files\\VideoLAN\\VLC\\vlc.exe",
                    "C:\\Program Files (x86)\\VideoLAN\\VLC\\vlc.exe",
                    "vlc"
                ),
                DesktopPlayerKind.FFPLAY to listOf("ffplay.exe", "ffplay")
            )

            else -> listOf(
                DesktopPlayerKind.MPV to listOf("/usr/bin/mpv", "/usr/local/bin/mpv", "mpv"),
                DesktopPlayerKind.VLC to listOf("/usr/bin/vlc", "/usr/local/bin/vlc", "vlc"),
                DesktopPlayerKind.FFPLAY to listOf("/usr/bin/ffplay", "/usr/local/bin/ffplay", "ffplay")
            )
        }

        for ((kind, paths) in candidates) {
            for (path in paths) {
                if (isExecutableAvailable(path, isWin)) {
                    return DetectedDesktopPlayer(kind = kind, executablePath = path)
                }
            }
        }
        return null
    }

    fun buildCommand(
        player: DetectedDesktopPlayer,
        request: DesktopLaunchRequest
    ): List<String> {
        return when (player.kind) {
            DesktopPlayerKind.MPV -> buildMpvCommand(player.executablePath, request)
            DesktopPlayerKind.IINA -> buildIinaCommand(player.executablePath, request)
            DesktopPlayerKind.VLC -> buildVlcCommand(player.executablePath, request)
            DesktopPlayerKind.FFPLAY -> buildFfplayCommand(player.executablePath, request)
        }
    }

    private fun buildMpvCommand(exe: String, req: DesktopLaunchRequest): List<String> {
        val args = mutableListOf(
            exe,
            "--force-window=yes",
            "--keep-open=yes",
            "--title=${req.title}",
            "--alang=${req.preferredAudioLang}",
            "--sub-scale=${String.format(Locale.US, "%.2f", req.subtitleStyle.size.mpvScale)}",
            "--sub-color=${req.subtitleStyle.color.mpvHex}",
            "--sub-pos=${req.subtitleStyle.position.mpvSubPos}"
        )
        when (req.subtitleStyle.background) {
            SubtitleBackgroundStyle.SHADOW -> {
                args += "--sub-back-color=#00000000"
                args += "--sub-border-size=2.0"
                args += "--sub-shadow-offset=2"
            }
            SubtitleBackgroundStyle.OUTLINE -> {
                args += "--sub-back-color=#00000000"
                args += "--sub-border-size=3.2"
                args += "--sub-shadow-offset=0"
            }
            SubtitleBackgroundStyle.SEMI_BOX -> {
                args += "--sub-back-color=#A6000000"
                args += "--sub-border-size=1.2"
                args += "--sub-shadow-offset=0"
            }
            SubtitleBackgroundStyle.SOLID_BOX -> {
                args += "--sub-back-color=#E6000000"
                args += "--sub-border-size=1.2"
                args += "--sub-shadow-offset=0"
            }
        }
        req.preferredSubLang?.let { args += "--slang=$it" }
        if (abs(req.initialSubtitleDelaySeconds) > 0.001) {
            args += "--sub-delay=${String.format(Locale.US, "%.3f", req.initialSubtitleDelaySeconds)}"
        }
        if (req.startSeconds > 5L) {
            args += "--start=${req.startSeconds}"
        }
        if (!req.subtitlePath.isNullOrBlank()) {
            args += "--sub-file=${req.subtitlePath}"
        }
        if (req.headers.isNotEmpty()) {
            val headerFields = req.headers.entries.joinToString(",") { "${it.key}: ${it.value}" }
            args += "--http-header-fields=$headerFields"
        }
        if (!req.ipcSocketPath.isNullOrBlank()) {
            args += "--input-ipc-server=${req.ipcSocketPath}"
        }
        args += req.streamUrl
        return args
    }

    private fun buildIinaCommand(exe: String, req: DesktopLaunchRequest): List<String> {
        val args = mutableListOf(exe, "--no-stdin")
        if (req.startSeconds > 5L) {
            args += "--mpv-start=${req.startSeconds}"
        }
        if (!req.subtitlePath.isNullOrBlank()) {
            args += "--mpv-sub-file=${req.subtitlePath}"
        }
        args += "--mpv-alang=${req.preferredAudioLang}"
        req.preferredSubLang?.let { args += "--mpv-slang=$it" }
        args += req.streamUrl
        return args
    }

    private fun buildVlcCommand(exe: String, req: DesktopLaunchRequest): List<String> {
        val args = mutableListOf(
            exe,
            "--meta-title=${req.title}"
        )
        if (req.startSeconds > 5L) {
            args += "--start-time=${req.startSeconds}"
        }
        if (!req.subtitlePath.isNullOrBlank()) {
            args += "--sub-file=${req.subtitlePath}"
        }
        req.headers["User-Agent"]?.let { ua ->
            args += "--http-user-agent=$ua"
        }
        args += req.streamUrl
        return args
    }

    private fun buildFfplayCommand(exe: String, req: DesktopLaunchRequest): List<String> {
        val args = mutableListOf(
            exe,
            "-window_title",
            req.title
        )
        if (req.startSeconds > 5L) {
            args += listOf("-ss", req.startSeconds.toString())
        }
        if (req.headers.isNotEmpty()) {
            val headerBlob = req.headers.entries.joinToString("\r\n") { "${it.key}: ${it.value}" }
            args += listOf("-headers", "$headerBlob\r\n")
        }
        args += req.streamUrl
        return args
    }

    suspend fun downloadSubtitleToTemp(
        httpClient: OkHttpClient,
        subtitleUrl: String
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(subtitleUrl).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                val ext = when {
                    subtitleUrl.contains(".vtt", ignoreCase = true) -> ".vtt"
                    subtitleUrl.contains(".ass", ignoreCase = true) -> ".ass"
                    else -> ".srt"
                }
                val file = File.createTempFile("freeflix_sub_", ext)
                file.deleteOnExit()
                file.writeBytes(bytes)
                file.absolutePath
            }
        }.getOrNull()
    }

    private fun isExecutableAvailable(candidate: String, isWin: Boolean): Boolean {
        val direct = File(candidate)
        if (direct.isAbsolute || candidate.contains(File.separatorChar)) {
            return direct.exists() && direct.canExecute()
        }
        val pathEnv = System.getenv("PATH").orEmpty()
        for (dir in pathEnv.split(File.pathSeparatorChar)) {
            if (dir.isBlank()) continue
            val f = File(dir, candidate)
            if (f.exists() && f.canExecute()) return true
            if (isWin && !candidate.endsWith(".exe", ignoreCase = true)) {
                val exe = File(dir, "$candidate.exe")
                if (exe.exists() && exe.canExecute()) return true
            }
        }
        return false
    }
}

class MpvIpcClient(
    private val socketPath: String,
    private val ioTimeoutMs: Long = 1_500L
) {
    private val nextRequestId = AtomicInteger(1)

    fun queryStatus(): MpvPlaybackStatus? {
        val paused = queryProperty("pause")?.jsonPrimitive?.booleanOrNull ?: return null
        val posSec = queryProperty("time-pos")?.jsonPrimitive?.doubleOrNull ?: 0.0
        val durSec = queryProperty("duration")?.jsonPrimitive?.doubleOrNull ?: 0.0
        return MpvPlaybackStatus(
            isPaused = paused,
            positionMs = (posSec * 1000.0).toLong().coerceAtLeast(0L),
            durationMs = (durSec * 1000.0).toLong().coerceAtLeast(0L)
        )
    }

    fun togglePause(): Boolean = sendCommand("""{"command":["cycle","pause"]}""")

    fun seekBySeconds(deltaSeconds: Int): Boolean =
        sendCommand("""{"command":["seek",$deltaSeconds,"relative"]}""")

    fun seekToSeconds(positionSeconds: Double): Boolean {
        val formatted = String.format(Locale.US, "%.3f", positionSeconds.coerceAtLeast(0.0))
        return sendCommand("""{"command":["seek",$formatted,"absolute"]}""")
    }

    fun setSubtitleDelaySeconds(delaySeconds: Double): Boolean {
        val formatted = String.format(Locale.US, "%.3f", delaySeconds)
        return sendCommand("""{"command":["set_property","sub-delay",$formatted]}""")
    }

    fun setSubtitleStyle(style: SubtitleStyleConfig): Boolean {
        val scaleStr = String.format(Locale.US, "%.2f", style.size.mpvScale)
        val okScale = sendCommand("""{"command":["set_property","sub-scale",$scaleStr]}""")
        val okColor = sendCommand("""{"command":["set_property","sub-color","${style.color.mpvHex}"]}""")
        val okPos = sendCommand("""{"command":["set_property","sub-pos",${style.position.mpvSubPos}]}""")
        val (backColor, borderSize, shadowOffset) = when (style.background) {
            SubtitleBackgroundStyle.SHADOW -> Triple("#00000000", "2.0", "2")
            SubtitleBackgroundStyle.OUTLINE -> Triple("#00000000", "3.2", "0")
            SubtitleBackgroundStyle.SEMI_BOX -> Triple("#A6000000", "1.2", "0")
            SubtitleBackgroundStyle.SOLID_BOX -> Triple("#E6000000", "1.2", "0")
        }
        sendCommand("""{"command":["set_property","sub-back-color","$backColor"]}""")
        sendCommand("""{"command":["set_property","sub-border-size",$borderSize]}""")
        sendCommand("""{"command":["set_property","sub-shadow-offset",$shadowOffset]}""")
        return okScale && okColor && okPos
    }

    fun quit(): Boolean = sendCommand("""{"command":["quit"]}""")

    private fun queryProperty(name: String): kotlinx.serialization.json.JsonElement? {
        val line = sendAndReadLine("""{"command":["get_property","$name"]}""") ?: return null
        return runCatching {
            val obj = StremioJson.instance.parseToJsonElement(line).jsonObject
            obj["data"]
        }.getOrNull()
    }

    private fun sendCommand(jsonLine: String): Boolean = sendAndReadLine(jsonLine) != null

    private fun sendAndReadLine(jsonLine: String): String? {
        val socketFile = File(socketPath)
        if (!socketFile.exists()) return null
        val reqId = nextRequestId.getAndIncrement()
        val payload = if (jsonLine.startsWith("{")) {
            """{"request_id":$reqId,${jsonLine.drop(1)}"""
        } else {
            jsonLine
        }
        return runCatching {
            val address = UnixDomainSocketAddress.of(socketPath)
            val deadlineMs = System.currentTimeMillis() + ioTimeoutMs
            SocketChannel.open(StandardProtocolFamily.UNIX).use { channel ->
                channel.configureBlocking(false)
                Selector.open().use { selector ->
                    if (!channel.connect(address)) {
                        val key = channel.register(selector, SelectionKey.OP_CONNECT)
                        while (!channel.finishConnect()) {
                            val remaining = deadlineMs - System.currentTimeMillis()
                            if (remaining <= 0L) return@runCatching null
                            selector.select(remaining)
                            if (!key.isValid) return@runCatching null
                        }
                        key.cancel()
                        selector.selectNow()
                    }

                    val outBuffer = ByteBuffer.wrap("$payload\n".toByteArray(StandardCharsets.UTF_8))
                    if (outBuffer.hasRemaining()) {
                        val writeKey = channel.register(selector, SelectionKey.OP_WRITE)
                        while (outBuffer.hasRemaining()) {
                            channel.write(outBuffer)
                            if (!outBuffer.hasRemaining()) break
                            val remaining = deadlineMs - System.currentTimeMillis()
                            if (remaining <= 0L) return@runCatching null
                            selector.select(remaining)
                            if (!writeKey.isValid) return@runCatching null
                        }
                        writeKey.cancel()
                        selector.selectNow()
                    }

                    val readKey = channel.register(selector, SelectionKey.OP_READ)
                    val buf = ByteBuffer.allocate(4096)
                    val sb = StringBuilder()
                    while (true) {
                        val remaining = deadlineMs - System.currentTimeMillis()
                        if (remaining <= 0L) return@runCatching null
                        selector.select(remaining)
                        if (!readKey.isValid) return@runCatching null
                        val n = channel.read(buf)
                        if (n < 0) return@runCatching null
                        if (n == 0) continue
                        buf.flip()
                        sb.append(StandardCharsets.UTF_8.decode(buf).toString())
                        buf.clear()

                        while (true) {
                            val nl = sb.indexOf("\n")
                            if (nl < 0) break
                            val line = sb.substring(0, nl).trim()
                            sb.delete(0, nl + 1)
                            if (line.isEmpty()) continue
                            val parsedId = runCatching {
                                StremioJson.instance.parseToJsonElement(line)
                                    .jsonObject["request_id"]?.jsonPrimitive?.intOrNull
                            }.getOrNull()
                            if (parsedId == reqId) {
                                return@runCatching line
                            }
                        }
                    }
                    null
                }
            }
        }.getOrNull()
    }
}
