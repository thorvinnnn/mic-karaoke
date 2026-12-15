package com.karaoke

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class PlayerActivity : ComponentActivity() {
    private lateinit var btn: Button
    private lateinit var status: TextView
    private val h = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            btn.text = if (Engine.playerRunning) "BERHENTI" else "MULAI MENERIMA SUARA"
            status.text = if (Engine.playerRunning)
                "Aktif. Paket diterima: ${Engine.packets}" else "Belum aktif."
            h.postDelayed(this, 500)
        }
    }
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { startSvc() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val box = Ui.box(this)
        box.addView(Ui.label(this, "HP Player", 26f, true))
        val ips = Net.localIps()
        box.addView(Ui.label(this,
            "\nIsi alamat IP ini di HP Mic:\n" + (if (ips.isEmpty()) "(tidak ada jaringan)" else ips.joinToString("\n")),
            18f, true))
        btn = Button(this)
        btn.setOnClickListener {
            if (Engine.playerRunning) {
                stopService(Intent(this, PlayerService::class.java))
            } else if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
                notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else startSvc()
        }
        box.addView(btn)
        status = Ui.label(this, "")
        box.addView(status)
        box.addView(Ui.slider(this, "Volume mic", 0f, 2f, Engine.micGain, "x") { Engine.micGain = it })
        box.addView(Ui.toggle(this, "Mute mic", Engine.muted) { Engine.muted = it })
        box.addView(Ui.label(this,
            "\nSetelah menekan MULAI, buka YouTube dan putar lagu seperti biasa. " +
            "Volume lagu diatur dengan tombol volume HP; volume mic diatur di sini. " +
            "Sambungkan HP ke speaker dengan kabel agar latensi minimal. " +
            "Biarkan layar menyala saat YouTube diputar.", 13f))
        setContentView(ScrollView(this).apply { addView(box) })
    }

    private fun startSvc() =
        ContextCompat.startForegroundService(this, Intent(this, PlayerService::class.java))

    override fun onResume() { super.onResume(); h.post(tick) }
    override fun onPause() { super.onPause(); h.removeCallbacks(tick) }
}
