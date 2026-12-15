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
import android.os.IBinder
import androidx.core.app.ServiceCompat
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/** HP Mic: rekam -> efek -> kirim UDP ke HP Player. */
class MicService : Service() {
    @Volatile private var run = false
    private var thread: Thread? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        ServiceCompat.startForeground(this, 1,
            Notif.build(this, MicService::class.java, "Mikrofon aktif"),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        val ip = intent?.getStringExtra("ip")
        if (ip.isNullOrBlank() || run) return START_NOT_STICKY
        run = true
        Engine.micRunning = true
        Engine.sent = 0
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "karaoke").also { it.acquire() }
        thread = Thread { loop(ip) }.also { it.priority = Thread.MAX_PRIORITY; it.start() }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun loop(ip: String) {
        var rec: AudioRecord? = null
        var sock: DatagramSocket? = null
        try {
            val addr = InetAddress.getByName(ip)
            sock = DatagramSocket()
            val min = AudioRecord.getMinBufferSize(Engine.SR,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            rec = AudioRecord(MediaRecorder.AudioSource.MIC, Engine.SR,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(min, Engine.FRAME * 2 * 4))
            val n = Engine.FRAME
            val shorts = ShortArray(n)
            val f = FloatArray(n)
            val pkt = ByteArray(2 + n * 2)
            var seq = 0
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
                pkt[0] = (seq shr 8).toByte(); pkt[1] = seq.toByte()
                for (i in 0 until n) {
                    val s = (f[i] * 32767f).toInt().coerceIn(-32768, 32767)
                    pkt[2 + i * 2] = s.toByte()
                    pkt[3 + i * 2] = (s shr 8).toByte()
                }
                try {
                    sock.send(DatagramPacket(pkt, pkt.size, addr, Engine.PORT))
                    Engine.sent++
                } catch (_: Exception) {}
                seq = (seq + 1) and 0xFFFF
            }
        } catch (_: Exception) {
        } finally {
            try { rec?.stop() } catch (_: Exception) {}
            rec?.release()
            sock?.close()
            Engine.micRunning = false
        }
    }

    override fun onDestroy() {
        run = false
        thread?.join(500)
        wifiLock?.let { if (it.isHeld) it.release() }
        Engine.micRunning = false
        super.onDestroy()
    }
}
