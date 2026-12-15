package com.karaoke.dsp

import kotlin.math.*

abstract class Effect {
    @Volatile var enabled = false
    abstract fun process(b: FloatArray, n: Int)
}

/** Echo: delay line + feedback */
class Echo(private val sr: Int) : Effect() {
    @Volatile var delayMs = 300f
    @Volatile var feedback = 0.35f
    @Volatile var mix = 0.25f
    private val buf = FloatArray(sr * 2)
    private var w = 0

    override fun process(b: FloatArray, n: Int) {
        val d = (delayMs * sr / 1000f).toInt().coerceIn(1, buf.size - 1)
        val fb = feedback.coerceIn(0f, 0.85f)
        for (i in 0 until n) {
            val del = buf[(w - d + buf.size) % buf.size]
            buf[w] = b[i] + del * fb
            b[i] = b[i] + del * mix
            w = (w + 1) % buf.size
        }
    }
}

/** Reverb: Freeverb sederhana (4 comb + 2 allpass) */
class Reverb(sr: Int) : Effect() {
    @Volatile var room = 0.7f
    @Volatile var damp = 0.4f
    @Volatile var mix = 0.25f

    private class Comb(size: Int) {
        val buf = FloatArray(size.coerceAtLeast(1)); var i = 0; var store = 0f
        fun p(x: Float, fb: Float, damp: Float): Float {
            val o = buf[i]
            store = o * (1 - damp) + store * damp
            buf[i] = x + store * fb
            if (++i >= buf.size) i = 0
            return o
        }
    }

    private class AllPass(size: Int) {
        val buf = FloatArray(size.coerceAtLeast(1)); var i = 0
        fun p(x: Float): Float {
            val bo = buf[i]
            val o = -x + bo
            buf[i] = x + bo * 0.5f
            if (++i >= buf.size) i = 0
            return o
        }
    }

    private val k = sr / 44100f
    private val combs = arrayOf(1116, 1188, 1277, 1356).map { Comb((it * k).toInt()) }.toTypedArray()
    private val aps = arrayOf(556, 441).map { AllPass((it * k).toInt()) }.toTypedArray()

    override fun process(b: FloatArray, n: Int) {
        val fb = room.coerceIn(0f, 1f) * 0.28f + 0.7f
        val d = damp.coerceIn(0f, 0.95f)
        for (i in 0 until n) {
            val x = b[i]
            val inp = x * 0.015f
            var s = 0f
            for (c in combs) s += c.p(inp, fb, d)
            for (a in aps) s = a.p(s)
            b[i] = x + s * 5f * mix
        }
    }
}

private class Biquad {
    var b0 = 1.0; var b1 = 0.0; var b2 = 0.0; var a1 = 0.0; var a2 = 0.0
    private var z1 = 0.0; private var z2 = 0.0
    fun set(nb0: Double, nb1: Double, nb2: Double, a0: Double, na1: Double, na2: Double) {
        b0 = nb0 / a0; b1 = nb1 / a0; b2 = nb2 / a0; a1 = na1 / a0; a2 = na2 / a0
    }
    fun p(x: Float): Float {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y.toFloat()
    }
}

/** Equalizer 3 band: low shelf 200 Hz, peaking 1 kHz, high shelf 4 kHz */
class Equalizer(private val sr: Int) : Effect() {
    @Volatile var lowDb = 0f
    @Volatile var midDb = 0f
    @Volatile var highDb = 0f
    private val low = Biquad(); private val mid = Biquad(); private val high = Biquad()
    private var cl = Float.NaN; private var cm = Float.NaN; private var ch = Float.NaN

    private fun lowShelf(f: Double, db: Double) {
        val a = 10.0.pow(db / 40); val w0 = 2 * PI * f / sr
        val cs = cos(w0); val al = sin(w0) / 2 * sqrt(2.0); val t = 2 * sqrt(a) * al
        low.set(a * ((a + 1) - (a - 1) * cs + t), 2 * a * ((a - 1) - (a + 1) * cs),
            a * ((a + 1) - (a - 1) * cs - t), (a + 1) + (a - 1) * cs + t,
            -2 * ((a - 1) + (a + 1) * cs), (a + 1) + (a - 1) * cs - t)
    }

    private fun highShelf(f: Double, db: Double) {
        val a = 10.0.pow(db / 40); val w0 = 2 * PI * f / sr
        val cs = cos(w0); val al = sin(w0) / 2 * sqrt(2.0); val t = 2 * sqrt(a) * al
        high.set(a * ((a + 1) + (a - 1) * cs + t), -2 * a * ((a - 1) + (a + 1) * cs),
            a * ((a + 1) + (a - 1) * cs - t), (a + 1) - (a - 1) * cs + t,
            2 * ((a - 1) - (a + 1) * cs), (a + 1) - (a - 1) * cs - t)
    }

    private fun peak(f: Double, db: Double, q: Double) {
        val a = 10.0.pow(db / 40); val w0 = 2 * PI * f / sr
        val cs = cos(w0); val al = sin(w0) / (2 * q)
        mid.set(1 + al * a, -2 * cs, 1 - al * a, 1 + al / a, -2 * cs, 1 - al / a)
    }

    override fun process(b: FloatArray, n: Int) {
        val l = lowDb; val m = midDb; val h = highDb
        if (l != cl) { lowShelf(200.0, l.toDouble()); cl = l }
        if (m != cm) { peak(1000.0, m.toDouble(), 0.8); cm = m }
        if (h != ch) { highShelf(4000.0, h.toDouble()); ch = h }
        for (i in 0 until n) b[i] = high.p(mid.p(low.p(b[i])))
    }
}

/** Pitch shifter sederhana: dua titik baca pada delay line dengan crossfade */
class PitchShifter(sr: Int) : Effect() {
    @Volatile var semitones = 0f
    private val win = (sr * 0.04f).toInt()
    private val buf = FloatArray(win * 4)
    private var w = 0
    private var ph = 0f

    private fun read(pos: Float): Float {
        var p = pos
        while (p < 0) p += buf.size
        val i = p.toInt() % buf.size
        val fr = p - floor(p)
        return buf[i] * (1 - fr) + buf[(i + 1) % buf.size] * fr
    }

    override fun process(b: FloatArray, n: Int) {
        val ratio = 2f.pow(semitones / 12f)
        val inc = (1f - ratio) / win
        for (i in 0 until n) {
            buf[w] = b[i]
            val p1 = ph
            var p2 = ph + 0.5f
            if (p2 >= 1f) p2 -= 1f
            val g1 = sin(PI.toFloat() * p1).let { it * it }
            val g2 = sin(PI.toFloat() * p2).let { it * it }
            b[i] = read(w - p1 * win) * g1 + read(w - p2 * win) * g2
            ph += inc
            if (ph >= 1f) ph -= 1f
            if (ph < 0f) ph += 1f
            w = (w + 1) % buf.size
        }
    }
}

/** Robot: ring modulator */
class Robot(private val sr: Int) : Effect() {
    @Volatile var freq = 70f
    @Volatile var mix = 0.8f
    private var phase = 0.0

    override fun process(b: FloatArray, n: Int) {
        val inc = 2 * PI * freq / sr
        for (i in 0 until n) {
            val y = b[i] * sin(phase).toFloat()
            b[i] = b[i] * (1 - mix) + y * mix
            phase += inc
            if (phase > 2 * PI) phase -= 2 * PI
        }
    }
}

/** Noise gate: meredam desis/suara latar saat tidak bernyanyi */
class NoiseGate(private val sr: Int) : Effect() {
    @Volatile var thresholdDb = -50f
    private var env = 0f
    private var gain = 1f

    override fun process(b: FloatArray, n: Int) {
        val thr = 10f.pow(thresholdDb / 20f)
        for (i in 0 until n) {
            val a = abs(b[i])
            env = if (a > env) a else env * 0.9995f
            val target = if (env > thr) 1f else 0f
            gain += (target - gain) * (if (target > gain) 0.02f else 0.0008f)
            b[i] *= gain
        }
    }
}

/**
 * Auto Tune: deteksi nada (YIN) -> tempel ke nada terdekat pada skala -> pitch shift.
 * Hanya cocok untuk suara satu nada (vokal), terbaik dengan earphone.
 */
class AutoTune(private val sr: Int) : Effect() {
    @Volatile var key = 0          // 0=C ... 11=B
    @Volatile var scale = 0        // 0 kromatik, 1 mayor, 2 minor
    @Volatile var strength = 1f    // 0..1
    @Volatile var speed = 0.5f     // 0..1

    private val shifter = PitchShifter(sr)
    private val ds = 3
    private val dsr = sr / ds
    private val w = 640
    private val tMin = 16
    private val tMax = 213
    private val win = FloatArray(1024)
    private val diff = FloatArray(tMax + 2)
    private val cmnd = FloatArray(tMax + 2)
    private var cur = 0f
    @Volatile var lastF0 = 0f
    @Volatile var lastCorrection = 0f

    private val majorSet = booleanArrayOf(true, false, true, false, true, true, false, true, false, true, false, true)
    private val minorSet = booleanArrayOf(true, false, true, true, false, true, false, true, true, false, true, false)

    private fun allowed(note: Int): Boolean {
        val pc = ((note - key) % 12 + 12) % 12
        return when (scale) { 1 -> majorSet[pc]; 2 -> minorSet[pc]; else -> true }
    }

    private fun detect(): Float {
        var e = 0f
        for (j in 0 until w) { val x = win[win.size - 1 - j]; e += x * x }
        if (sqrt(e / w) < 0.01f) return 0f
        val off = win.size - w - tMax - 1
        for (t in 1..tMax + 1) {
            var s = 0f
            for (j in 0 until w) { val d = win[off + j] - win[off + j + t]; s += d * d }
            diff[t] = s
        }
        var acc = 0f
        for (t in 1..tMax + 1) {
            acc += diff[t]
            cmnd[t] = if (acc > 0f) diff[t] * t / acc else 1f
        }
        var best = 0
        var t = tMin
        while (t <= tMax) {
            if (cmnd[t] < 0.15f) {
                while (t + 1 <= tMax && cmnd[t + 1] < cmnd[t]) t++
                best = t
                break
            }
            t++
        }
        if (best == 0) return 0f
        val a = cmnd[best - 1]; val b = cmnd[best]; val c = cmnd[best + 1]
        val den = a - 2 * b + c
        val tau = if (abs(den) > 1e-9f) best + (a - c) / (2 * den) else best.toFloat()
        return dsr / tau
    }

    override fun process(b: FloatArray, n: Int) {
        val m = n / ds
        System.arraycopy(win, m, win, 0, win.size - m)
        for (k in 0 until m) {
            var s = 0f
            for (q in 0 until ds) s += b[k * ds + q]
            win[win.size - m + k] = s / ds
        }
        val f0 = detect()
        lastF0 = f0
        if (f0 in 60f..1100f) {
            val midi = 69f + 12f * ln(f0 / 440f) / ln(2f)
            val r = midi.roundToInt()
            var bestNote = r
            var bestDist = Float.MAX_VALUE
            for (nn in r - 2..r + 2) {
                if (allowed(nn)) {
                    val dist = abs(nn - midi)
                    if (dist < bestDist) { bestDist = dist; bestNote = nn }
                }
            }
            val target = (bestNote - midi).coerceIn(-2.5f, 2.5f) * strength
            cur += (target - cur) * (0.03f + speed * 0.5f)
        } else {
            cur += (0f - cur) * 0.05f
        }
        lastCorrection = cur
        shifter.semitones = cur
        shifter.process(b, n)
    }
}

/** Rantai efek: Gain -> Gate -> AutoTune -> Pitch -> Robot -> EQ -> Echo -> Reverb -> Limiter */
class EffectChain(sr: Int) {
    @Volatile var inputGain = 1f
    val gate = NoiseGate(sr)
    val autotune = AutoTune(sr)
    val pitch = PitchShifter(sr)
    val robot = Robot(sr)
    val eq = Equalizer(sr)
    val echo = Echo(sr)
    val reverb = Reverb(sr)
    private val order = arrayOf<Effect>(gate, autotune, pitch, robot, eq, echo, reverb)

    fun process(b: FloatArray, n: Int) {
        val g = inputGain
        for (i in 0 until n) b[i] *= g
        for (e in order) if (e.enabled) e.process(b, n)
        for (i in 0 until n) b[i] = b[i].coerceIn(-1f, 1f)
    }
}
