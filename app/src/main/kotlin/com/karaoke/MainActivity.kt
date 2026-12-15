package com.karaoke

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.ScrollView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val box = Ui.box(this)
        box.addView(Ui.label(this, "Karaoke WiFi", 28f, true))
        box.addView(Ui.label(this, "\nPilih peran HP ini:"))
        box.addView(Button(this).apply {
            text = "HP MIC (suara + efek)"
            setOnClickListener { startActivity(Intent(this@MainActivity, MicActivity::class.java)) }
        })
        box.addView(Button(this).apply {
            text = "HP PLAYER (putar lagu + keluar ke speaker)"
            setOnClickListener { startActivity(Intent(this@MainActivity, PlayerActivity::class.java)) }
        })
        box.addView(Ui.label(this,
            "\nKedua HP harus di WiFi yang sama (atau salah satunya hotspot). " +
            "Lagu diputar sendiri lewat aplikasi YouTube di HP Player.", 13f))
        setContentView(ScrollView(this).apply { addView(box) })
    }
}
