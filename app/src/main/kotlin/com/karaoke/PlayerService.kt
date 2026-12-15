package com.karaoke

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.wifi.WifiManager
import android.os.IBinder
import androidx.core.app.ServiceCompat
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * HP Player: terima suara mic lewat UDP, putar via AudioTrack.
 * Sengaja TIDAK meminta audio focus, jadi YouTube tetap jalan bersamaan.
 */
class PlayerService : Service() {
    @Volatile private var run = false
    private var rx: Thread? = null
    private var play: Thread? = null
    private var socket: DatagramSocket? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private val queue = LinkedBlockingQueue<ShortArray>()

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        ServiceCompat.startForeground(this, 2,
            Notif.build(this, PlayerService::class.java, "Menunggu suara dari HP Mic"),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        if (run) return START_NOT_STICKY
        run = true
        Engine.playerRunning = true
        Engine.packets = 0
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "karaoke").also { it.acquire() }
        rx = Thread { receiveLoop() }.also { it.start() }
        play = Thread { playLoop() }.also { it.priority = Thread.MAX_PRIORITY; it.start() }
        return START_NOT_STICKY
    }

    private fun receiveLoop() {
        try {
            val s = DatagramSocket(null)
            s.reuseAddress = true
            s.bind(InetSocketAddress(Engine.PORT))
            s.soTimeout = 500
            socket = s
            val buf = ByteArray(2048)
            val p = DatagramPacket(buf, buf.size)
            while (run) {
                try { s.receive(p) } catch (_: java.net.SocketTimeoutException) { continue }
                val n = (p.length - 2) / 2
                if (n <= 0) continue
                val out = ShortArray(n)
                for (i in 0 until n) {
                    out[i] = ((buf[3 + i * 2].toInt() shl 8) or (buf[2 + i * 2].toInt() and 0xFF)).toShort()
                }
                queue.offer(out)
                while (queue.size > 8) queue.poll()   // jaga latensi: buang paket tertua
                Engine.packets++
            }
        } catch (_: Exception) {
        } finally {
            socket?.close()
        }
    }

    private fun playLoop() {
        var track: AudioTrack? = null
        try {
            val min = AudioTrack.getMinBufferSize(Engine.SR,
                AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder()
                    .setSampleRate(Engine.SR)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setBufferSizeInBytes(maxOf(min, Engine.FRAME * 2 * 3))
                .build()
            track.play()
            var primed = false
            while (run) {
                if (!primed) {
                    if (queue.size >= 3) primed = true else { Thread.sleep(5); continue }
                }
                val s = queue.poll(100, TimeUnit.MILLISECONDS)
                if (s == null) { primed = false; continue }
                val g = if (Engine.muted) 0f else Engine.micGain
                for (i in s.indices) s[i] = (s[i] * g).toInt().coerceIn(-32768, 32767).toShort()
                track.write(s, 0, s.size)
            }
        } catch (_: Exception) {
        } finally {
            try { track?.stop() } catch (_: Exception) {}
            track?.release()
            Engine.playerRunning = false
        }
    }

    override fun onDestroy() {
        run = false
        socket?.close()
        rx?.join(500)
        play?.join(500)
        wifiLock?.let { if (it.isHeld) it.release() }
        Engine.playerRunning = false
        super.onDestroy()
    }
}
