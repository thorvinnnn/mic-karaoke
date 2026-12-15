package com.karaoke.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.karaoke.Engine
import com.karaoke.dsp.Effect

private var persistHook: ((String, Float) -> Unit)? = null

/** Satu parameter efek (slider, atau pilihan jika [options] tidak null). */
class Param(
    val key: String,
    val label: String,
    val min: Float,
    val max: Float,
    val unit: String,
    val def: Float,
    val options: List<String>? = null,
    private val push: (Float) -> Unit,
) {
    var value by mutableFloatStateOf(def)
        private set

    fun set(v: Float) {
        value = v
        push(v)
        persistHook?.invoke(key, v)
    }
}

class FxUnit(
    val id: String,
    val title: String,
    val subtitle: String,
    private val effect: Effect,
    val params: List<Param>,
) {
    var enabled by mutableStateOf(false)
        private set

    fun setEnabled(v: Boolean) {
        enabled = v
        effect.enabled = v
        persistHook?.invoke("$id.en", if (v) 1f else 0f)
    }
}

class Preset(val name: String, val emoji: String, val on: Set<String>, val v: Map<String, Float>)

/** Model efek + penyimpanan pengaturan + preset. */
object Fx {
    private var inited = false
    lateinit var gain: Param
    lateinit var units: List<FxUnit>
    var active by mutableStateOf<String?>(null)

    val presets = listOf(
        Preset("Natural", "🎤", setOf("reverb"),
            mapOf("reverb.room" to .5f, "reverb.mix" to .2f)),
        Preset("Studio", "🎧", setOf("gate", "eq", "reverb"),
            mapOf("gate.thr" to -52f, "eq.low" to 2f, "eq.mid" to 1f, "eq.high" to 3f,
                "reverb.room" to .55f, "reverb.mix" to .2f)),
        Preset("Konser", "🏟️", setOf("eq", "echo", "reverb"),
            mapOf("eq.high" to 2f, "echo.delay" to 350f, "echo.fb" to .3f, "echo.mix" to .22f,
                "reverb.room" to .9f, "reverb.mix" to .4f)),
        Preset("Gema", "⛰️", setOf("echo", "reverb"),
            mapOf("echo.delay" to 450f, "echo.fb" to .55f, "echo.mix" to .45f,
                "reverb.room" to .6f, "reverb.mix" to .3f)),
        Preset("Auto Tune", "✨", setOf("autotune", "reverb"),
            mapOf("tune.speed" to .8f, "reverb.room" to .5f, "reverb.mix" to .2f)),
        Preset("Anak kecil", "🐿️", setOf("pitch", "reverb"),
            mapOf("pitch.semi" to 6f, "reverb.mix" to .15f)),
        Preset("Raksasa", "🦖", setOf("pitch", "eq", "reverb"),
            mapOf("pitch.semi" to -7f, "eq.low" to 6f, "reverb.room" to .6f, "reverb.mix" to .2f)),
        Preset("Robot", "🤖", setOf("robot", "reverb"),
            mapOf("robot.freq" to 70f, "robot.mix" to .85f, "reverb.mix" to .15f)),
    )

    private val notes = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun init(ctx: Context) {
        if (inited) return
        inited = true
        val prefs = ctx.getSharedPreferences("fx", Context.MODE_PRIVATE)
        val c = Engine.chain

        gain = Param("gain", "Gain mikrofon", 0f, 3f, "x", 1f) { c.inputGain = it }
        units = listOf(
            FxUnit("gate", "Noise Gate", "Meredam desis & suara latar saat diam", c.gate, listOf(
                Param("gate.thr", "Ambang", -70f, -20f, " dB", -50f) { c.gate.thresholdDb = it })),
            FxUnit("autotune", "Auto Tune", "Koreksi nada otomatis (beta, terbaik dengan earphone)", c.autotune, listOf(
                Param("tune.key", "Nada dasar", 0f, 11f, "", 0f, notes) { c.autotune.key = it.toInt() },
                Param("tune.scale", "Skala", 0f, 2f, "", 0f, listOf("Kromatik", "Mayor", "Minor")) { c.autotune.scale = it.toInt() },
                Param("tune.strength", "Kekuatan", 0f, 1f, "", 1f) { c.autotune.strength = it },
                Param("tune.speed", "Kecepatan koreksi", 0f, 1f, "", 0.5f) { c.autotune.speed = it })),
            FxUnit("pitch", "Pitch / Voice Changer", "Naik-turunkan nada suara", c.pitch, listOf(
                Param("pitch.semi", "Nada", -12f, 12f, " semiton", 0f) { c.pitch.semitones = it })),
            FxUnit("robot", "Robot", "Suara robotik", c.robot, listOf(
                Param("robot.freq", "Frekuensi", 30f, 200f, " Hz", 70f) { c.robot.freq = it },
                Param("robot.mix", "Campuran", 0f, 1f, "", 0.8f) { c.robot.mix = it })),
            FxUnit("eq", "Equalizer", "Atur bass, mid, dan treble", c.eq, listOf(
                Param("eq.low", "Bass", -12f, 12f, " dB", 0f) { c.eq.lowDb = it },
                Param("eq.mid", "Mid", -12f, 12f, " dB", 0f) { c.eq.midDb = it },
                Param("eq.high", "Treble", -12f, 12f, " dB", 0f) { c.eq.highDb = it })),
            FxUnit("echo", "Echo", "Pantulan suara berulang", c.echo, listOf(
                Param("echo.delay", "Jeda", 50f, 600f, " ms", 300f) { c.echo.delayMs = it },
                Param("echo.fb", "Pengulangan", 0f, 0.8f, "", 0.35f) { c.echo.feedback = it },
                Param("echo.mix", "Campuran", 0f, 1f, "", 0.25f) { c.echo.mix = it })),
            FxUnit("reverb", "Reverb", "Gema ruangan", c.reverb, listOf(
                Param("reverb.room", "Ukuran ruang", 0f, 1f, "", 0.6f) { c.reverb.room = it },
                Param("reverb.damp", "Redaman", 0f, 0.95f, "", 0.4f) { c.reverb.damp = it },
                Param("reverb.mix", "Campuran", 0f, 1f, "", 0.22f) { c.reverb.mix = it })),
        )

        // Terapkan nilai bawaan ke mesin, lalu muat pengaturan tersimpan.
        gain.set(1f)
        units.forEach { u -> u.params.forEach { it.set(it.def) } }
        if (prefs.contains("inited")) {
            if (prefs.contains("gain")) gain.set(prefs.getFloat("gain", 1f))
            units.forEach { u ->
                if (prefs.contains("${u.id}.en")) u.setEnabled(prefs.getFloat("${u.id}.en", 0f) > 0.5f)
                u.params.forEach { p -> if (prefs.contains(p.key)) p.set(prefs.getFloat(p.key, p.def)) }
            }
            active = prefs.getString("preset", null)
        } else {
            applyPreset(presets[0])
            prefs.edit().putBoolean("inited", true).apply()
        }
        persistHook = { k, v -> prefs.edit().putFloat(k, v).apply() }
        // Simpan nama preset aktif saat berubah
        presetSaver = { name -> prefs.edit().putString("preset", name).apply() }
    }

    private var presetSaver: ((String?) -> Unit)? = null

    fun applyPreset(p: Preset) {
        units.forEach { u ->
            u.setEnabled(u.id in p.on)
            u.params.forEach { it.set(p.v[it.key] ?: it.def) }
        }
        active = p.name
        presetSaver?.invoke(p.name)
    }
}
