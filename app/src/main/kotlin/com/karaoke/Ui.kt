package com.karaoke

import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.widget.*

object Ui {
    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun label(c: Context, s: String, size: Float = 14f, bold: Boolean = false) =
        TextView(c).apply {
            text = s; textSize = size
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    fun box(c: Context) = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(c, 16), dp(c, 24), dp(c, 16), dp(c, 24))
    }

    fun slider(c: Context, name: String, min: Float, max: Float, init: Float,
               unit: String = "", onChange: (Float) -> Unit): View {
        val tv = TextView(c)
        val sb = SeekBar(c)
        sb.max = 1000
        fun upd(v: Float) { tv.text = "$name: ${"%.2f".format(v)} $unit" }
        sb.progress = ((init - min) / (max - min) * 1000).toInt()
        upd(init)
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                val v = min + (max - min) * p / 1000f
                upd(v); onChange(v)
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        })
        return LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(c, 4), 0, dp(c, 4))
            addView(tv); addView(sb)
        }
    }

    fun toggle(c: Context, name: String, init: Boolean, onChange: (Boolean) -> Unit) =
        Switch(c).apply {
            text = name; textSize = 17f; isChecked = init
            setPadding(0, dp(c, 16), 0, dp(c, 4))
            setOnCheckedChangeListener { _, on -> onChange(on) }
        }
}
