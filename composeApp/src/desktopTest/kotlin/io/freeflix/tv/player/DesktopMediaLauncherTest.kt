package io.freeflix.tv.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopMediaLauncherTest {

    @Test
    fun `builds mpv command with resume offset, headers, subtitle, and IPC socket`() {
        val player = DetectedDesktopPlayer(DesktopPlayerKind.MPV, "/opt/homebrew/bin/mpv")
        val cmd = DesktopMediaLauncher.buildCommand(
            player = player,
            request = DesktopLaunchRequest(
                streamUrl = "https://debrid.example.com/movie.mkv",
                title = "The Matrix",
                headers = mapOf("User-Agent" to "FreeFlix/1.0"),
                subtitlePath = "/tmp/sub.srt",
                startSeconds = 120L,
                preferredAudioLang = "eng,en,fre",
                preferredSubLang = "fre,fra,fr",
                ipcSocketPath = "/tmp/mpv.sock",
                initialSubtitleDelaySeconds = -1.25
            )
        )

        assertEquals("/opt/homebrew/bin/mpv", cmd.first())
        assertEquals("https://debrid.example.com/movie.mkv", cmd.last())
        assertTrue(cmd.contains("--start=120"))
        assertTrue(cmd.contains("--sub-file=/tmp/sub.srt"))
        assertTrue(cmd.contains("--input-ipc-server=/tmp/mpv.sock"))
        assertTrue(cmd.contains("--http-header-fields=User-Agent: FreeFlix/1.0"))
        assertTrue(cmd.contains("--slang=fre,fra,fr"))
        assertTrue(cmd.contains("--sub-delay=-1.250"))
    }

    @Test
    fun `builds VLC and ffplay commands cleanly`() {
        val vlc = DetectedDesktopPlayer(DesktopPlayerKind.VLC, "/Applications/VLC.app/Contents/MacOS/VLC")
        val vlcCmd = DesktopMediaLauncher.buildCommand(
            player = vlc,
            request = DesktopLaunchRequest(
                streamUrl = "https://debrid.example.com/ep1.mkv",
                title = "Breaking Bad · S1·E1",
                subtitlePath = "/tmp/ep1.srt",
                startSeconds = 45L
            )
        )
        assertTrue(vlcCmd.contains("--start-time=45"))
        assertTrue(vlcCmd.contains("--sub-file=/tmp/ep1.srt"))
        assertEquals("https://debrid.example.com/ep1.mkv", vlcCmd.last())

        val ffplay = DetectedDesktopPlayer(DesktopPlayerKind.FFPLAY, "/opt/homebrew/bin/ffplay")
        val ffplayCmd = DesktopMediaLauncher.buildCommand(
            player = ffplay,
            request = DesktopLaunchRequest(
                streamUrl = "https://debrid.example.com/ep1.mkv",
                title = "Breaking Bad",
                startSeconds = 30L
            )
        )
        assertTrue(ffplayCmd.contains("-ss"))
        assertTrue(ffplayCmd.contains("30"))
        assertEquals("https://debrid.example.com/ep1.mkv", ffplayCmd.last())
    }
}
