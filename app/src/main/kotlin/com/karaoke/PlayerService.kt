package com.karaoke

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max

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
    private var wakeLock: PowerManager.WakeLock? = null
    private var registrar: Registrar? = null
    private val queue = LinkedBlockingQueue<ShortArray>()

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Engine.onStateChanged = {
            getSystemService(NotificationManager::class.java).notify(2, Notif.player(this))
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "STOP" -> { stopSelf(); return START_NOT_STICKY }
            "MUTE" -> { Engine.changeMuted(!Engine.muted); return START_NOT_STICKY }
        }
        ServiceCompat.startForeground(this, 2, Notif.player(this),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        if (run) return START_NOT_STICKY
        run = true
        Engine.muted = false                 // selalu mulai dalam keadaan tidak dibisukan
        Engine.playerRunning = true
        Engine.packets = 0
        Engine.lossPct = 0
        Engine.peer = null
        Engine.lastRxMs = 0
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "karaoke:wifi").also { it.acquire() }
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "karaoke:player").also { it.acquire() }
        registrar = Registrar(this).also { it.register() }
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
            val pong = ByteArray(11)
            pong[0] = Proto.MAGIC; pong[1] = Proto.PONG
            var lastSeq = -1
            var recv = 0
            var lost = 0
            while (run) {
                p.length = buf.size            // wajib direset: panjang paket menyusut setelah tiap receive
                try { s.receive(p) } catch (_: SocketTimeoutException) { continue }
                if (p.length < 2 || buf[0] != Proto.MAGIC) continue
                when (buf[1]) {
                    Proto.AUDIO -> {
                        if (p.length <= Proto.AUDIO_HEADER) continue
                        val seq = ((buf[2].toInt() and 0xFF) shl 8) or (buf[3].toInt() and 0xFF)
                        if (lastSeq >= 0) {
                            val gap = (seq - lastSeq - 1) and 0xFFFF
                            if (gap in 1..500) lost += gap
                        }
                        lastSeq = seq
                        recv++
                        val n = (p.length - Proto.AUDIO_HEADER) / 2
                        val out = ShortArray(n)
                        for (i in 0 until n) {
                            out[i] = ((buf[5 + i * 2].toInt() shl 8) or (buf[4 + i * 2].toInt() and 0xFF)).toShort()
                        }
                        queue.offer(out)
                        while (queue.size > Engine.jitterPrime + 6) queue.poll()   // jaga latensi
                        Engine.packets++
                        Engine.peer = p.address.hostAddress
                        Engine.lastRxMs = System.currentTimeMillis()
                    }
                    Proto.PING -> {
                        if (p.length >= 10) {
                            System.arraycopy(buf, 2, pong, 2, 8)
                            val total = recv + lost
                            val pct = if (total > 0) lost * 100 / total else 0
                            pong[10] = pct.coerceIn(0, 100).toByte()
                            Engine.lossPct = pct
                            recv = 0; lost = 0
                            try { s.send(DatagramPacket(pong, pong.size, p.address, p.port)) } catch (_: Exception) {}
                        }
                    }
                }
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
                .setBufferSizeInBytes(max(min, Engine.FRAME * 2 * 3))
                .build()
            track.play()
            var primed = false
            while (run) {
                if (!primed) {
                    if (queue.size >= Engine.jitterPrime) primed = true else { Thread.sleep(3); continue }
                }
                Engine.queuedFrames = queue.size
                val s = queue.poll(100, TimeUnit.MILLISECONDS)
                if (s == null) { primed = false; Engine.playLevel = 0f; continue }
                val g = if (Engine.muted) 0f else Engine.micGain
                var peak = 0f
                for (i in s.indices) {
                    val v = (s[i] * g).toInt().coerceIn(-32768, 32767)
                    s[i] = v.toShort()
                    peak = max(peak, abs(v) / 32768f)
                }
                Engine.playLevel = max(peak, Engine.playLevel * 0.93f)
                track.write(s, 0, s.size)
            }
        } catch (_: Exception) {
        } finally {
            try { track?.stop() } catch (_: Exception) {}
            track?.release()
            Engine.playerRunning = false
            Engine.playLevel = 0f
        }
    }

    override fun onDestroy() {
        run = false
        Engine.onStateChanged = null
        registrar?.unregister()
        socket?.close()
        rx?.join(500)
        play?.join(500)
        wifiLock?.let { if (it.isHeld) it.release() }
        wakeLock?.let { if (it.isHeld) it.release() }
        Engine.playerRunning = false
        super.onDestroy()
    }
}
