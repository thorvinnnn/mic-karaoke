package com.karaoke

import com.karaoke.dsp.EffectChain

/** State bersama antara UI dan service (satu proses). */
object Engine {
    const val SR = 48000
    const val FRAME = 480          // 10 ms
    const val PORT = 50005

    val chain = EffectChain(SR)

    // Sisi Player
    @Volatile var micGain = 1f     // 0..2
    @Volatile var muted = false
    @Volatile var packets = 0L
    @Volatile var playerRunning = false

    // Sisi Mic
    @Volatile var micRunning = false
    @Volatile var sent = 0L
}
