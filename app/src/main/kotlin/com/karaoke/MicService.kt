package com.karaoke

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.abs
import kotlin.math.max

/** HP Mic: rekam -> efek -> kirim UDP ke HP Player. */
class MicService : Service() {
    @Volatile private var run = false
    private var thread: Thread? = null
    private var rxThread: Thread? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        ServiceCompat.startForeground(this, 1, Notif.mic(this),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        val ip = intent?.getStringExtra("ip")
        if (ip.isNullOrBlank() || run) return START_NOT_STICKY
        run = true
        Engine.micRunning = true
        Engine.sent = 0
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "karaoke:wifi").also { it.acquire() }
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "karaoke:mic").also { it.acquire() }
        thread = Thread { loop(ip) }.also { it.priority = Thread.MAX_PRIORITY; it.start() }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun loop(ip: String) {
        var rec: AudioRecord? = null
        var sock: DatagramSocket? = null
        try {
            val addr = InetAddress.getByName(ip)
            val s = DatagramSocket()
            sock = s

            // Penerima PONG untuk mengukur latensi jaringan
            rxThread = Thread {
                val b = ByteArray(64)
                val p = DatagramPacket(b, b.size)
                while (run && !s.isClosed) {
                    try {
                        p.length = b.size
                        s.receive(p)
                        if (p.length >= 11 && b[0] == Proto.MAGIC && b[1] == Proto.PONG) {
                            var ts = 0L
                            for (k in 0 until 8) ts = (ts shl 8) or (b[2 + k].toLong() and 0xFF)
                            Engine.rttMs = ((System.nanoTime() - ts) / 1_000_000).toInt()
                            Engine.remoteLoss = b[10].toInt() and 0xFF
                            Engine.lastPongMs = System.currentTimeMillis()
                        }
                    } catch (_: Exception) {
                        if (s.isClosed) break
                    }
                }
            }.also { it.start() }

            val min = AudioRecord.getMinBufferSize(Engine.SR,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            // VOICE_PERFORMANCE: jalur latensi rendah tanpa pemrosesan berlebih (Android 10+)
            val source = if (Build.VERSION.SDK_INT >= 29) MediaRecorder.AudioSource.VOICE_PERFORMANCE
                         else MediaRecorder.AudioSource.MIC
            rec = AudioRecord(source, Engine.SR,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                max(min, Engine.FRAME * 2 * 4))

            val n = Engine.FRAME
            val shorts = ShortArray(n)
            val f = FloatArray(n)
            val pkt = ByteArray(Proto.AUDIO_HEADER + n * 2)
            pkt[0] = Proto.MAGIC; pkt[1] = Proto.AUDIO
            val ping = ByteArray(10)
            ping[0] = Proto.MAGIC; ping[1] = Proto.PING
            var seq = 0
            var lastPing = 0L
            rec.startRecording()
            while (run) {
                var got = 0
                while (got < n && run) {
                    val r = rec.read(shorts, got, n - got)
                    if (r < 0) { run = false; break }
                    got += r
                }
                if (!run) break
                for (i in 0 until n) f[i] = shorts[i] / 32768f
                Engine.chain.process(f, n)

                var peak = 0f
                pkt[2] = (seq shr 8).toByte(); pkt[3] = seq.toByte()
                for (i in 0 until n) {
                    peak = max(peak, abs(f[i]))
                    val v = (f[i] * 32767f).toInt().coerceIn(-32768, 32767)
                    pkt[4 + i * 2] = v.toByte()
                    pkt[5 + i * 2] = (v shr 8).toByte()
                }
                Engine.micLevel = max(peak, Engine.micLevel * 0.93f)

                try {
                    s.send(DatagramPacket(pkt, pkt.size, addr, Engine.PORT))
                    Engine.sent++
                    val now = System.currentTimeMillis()
                    if (now - lastPing >= 1000) {
                        lastPing = now
                        val t = System.nanoTime()
                        for (k in 0 until 8) ping[2 + k] = (t shr (56 - 8 * k)).toByte()
                        s.send(DatagramPacket(ping, ping.size, addr, Engine.PORT))
                    }
                } catch (_: Exception) {}
                seq = (seq + 1) and 0xFFFF
            }
        } catch (_: Exception) {
        } finally {
            try { rec?.stop() } catch (_: Exception) {}
            rec?.release()
            sock?.close()
            Engine.micRunning = false
            Engine.micLevel = 0f
        }
    }

    override fun onDestroy() {
        run = false
        thread?.join(500)
        rxThread?.join(300)
        wifiLock?.let { if (it.isHeld) it.release() }
        wakeLock?.let { if (it.isHeld) it.release() }
        Engine.micRunning = false
        super.onDestroy()
    }
}
