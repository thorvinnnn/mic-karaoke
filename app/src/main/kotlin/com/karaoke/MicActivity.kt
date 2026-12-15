package com.karaoke

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class MicActivity : ComponentActivity() {
    private lateinit var btn: Button
    private lateinit var ip: EditText
    private val h = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            btn.text = if (Engine.micRunning) "BERHENTI" else "MULAI KIRIM SUARA"
            h.postDelayed(this, 500)
        }
    }
    private val perms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED) startMic()
        else Toast.makeText(this, "Izin mikrofon diperlukan", Toast.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val c = Engine.chain
        val box = Ui.box(this)
        box.addView(Ui.label(this, "HP Mic", 26f, true))
        box.addView(Ui.label(this, "\nIP HP Player (lihat di layar HP Player):"))
        ip = EditText(this).apply {
            hint = "contoh 192.168.1.5"
            inputType = InputType.TYPE_CLASS_TEXT
            setText(getSharedPreferences("k", Context.MODE_PRIVATE).getString("ip", ""))
        }
        box.addView(ip)
        btn = Button(this)
        btn.setOnClickListener {
            if (Engine.micRunning) stopService(Intent(this, MicService::class.java))
            else {
                val need = mutableListOf(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= 33) need.add(Manifest.permission.POST_NOTIFICATIONS)
                perms.launch(need.toTypedArray())
            }
        }
        box.addView(btn)
        box.addView(Ui.label(this,
            "Tips: pakai earphone kabel untuk memantau suara sendiri, dan jauhkan mic dari speaker agar tidak howling.", 12f))

        box.addView(Ui.slider(this, "Gain mic", 0f, 3f, c.inputGain, "x") { c.inputGain = it })

        box.addView(Ui.toggle(this, "Echo", c.echo.enabled) { c.echo.enabled = it })
        box.addView(Ui.slider(this, "Delay", 50f, 600f, c.echo.delayMs, "ms") { c.echo.delayMs = it })
        box.addView(Ui.slider(this, "Feedback", 0f, 0.8f, c.echo.feedback) { c.echo.feedback = it })
        box.addView(Ui.slider(this, "Mix", 0f, 1f, c.echo.mix) { c.echo.mix = it })

        box.addView(Ui.toggle(this, "Reverb", c.reverb.enabled) { c.reverb.enabled = it })
        box.addView(Ui.slider(this, "Ruang", 0f, 1f, c.reverb.room) { c.reverb.room = it })
        box.addView(Ui.slider(this, "Redaman", 0f, 0.95f, c.reverb.damp) { c.reverb.damp = it })
        box.addView(Ui.slider(this, "Mix", 0f, 1f, c.reverb.mix) { c.reverb.mix = it })

        box.addView(Ui.toggle(this, "Equalizer", c.eq.enabled) { c.eq.enabled = it })
        box.addView(Ui.slider(this, "Bass", -12f, 12f, c.eq.lowDb, "dB") { c.eq.lowDb = it })
        box.addView(Ui.slider(this, "Mid", -12f, 12f, c.eq.midDb, "dB") { c.eq.midDb = it })
        box.addView(Ui.slider(this, "Treble", -12f, 12f, c.eq.highDb, "dB") { c.eq.highDb = it })

        box.addView(Ui.toggle(this, "Pitch", c.pitch.enabled) { c.pitch.enabled = it })
        box.addView(Ui.slider(this, "Nada", -12f, 12f, c.pitch.semitones, "semiton") { c.pitch.semitones = it })

        box.addView(Ui.toggle(this, "Robot", c.robot.enabled) { c.robot.enabled = it })
        box.addView(Ui.slider(this, "Frekuensi", 30f, 200f, c.robot.freq, "Hz") { c.robot.freq = it })
        box.addView(Ui.slider(this, "Mix", 0f, 1f, c.robot.mix) { c.robot.mix = it })

        setContentView(ScrollView(this).apply { addView(box) })
    }

    private fun startMic() {
        val addr = ip.text.toString().trim()
        if (addr.isEmpty()) {
            Toast.makeText(this, "Isi IP HP Player dulu", Toast.LENGTH_SHORT).show(); return
        }
        getSharedPreferences("k", Context.MODE_PRIVATE).edit().putString("ip", addr).apply()
        ContextCompat.startForegroundService(this,
            Intent(this, MicService::class.java).putExtra("ip", addr))
    }

    override fun onResume() { super.onResume(); h.post(tick) }
    override fun onPause() { super.onPause(); h.removeCallbacks(tick) }
}
