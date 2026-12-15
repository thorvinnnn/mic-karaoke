package com.karaoke

import com.karaoke.dsp.EffectChain

/** State bersama antara UI dan service (satu proses). */
object Engine {
    const val SR = 48000
    const val FRAME = 480          // 10 ms
    const val PORT = 50005

    val chain = EffectChain(SR)

    // Sisi Player
    @Volatile var micGain = 1f
    @Volatile var muted = false
    @Volatile var jitterPrime = 4          // jumlah frame (10 ms) yang ditampung sebelum diputar
    @Volatile var playerRunning = false
    @Volatile var packets = 0L
    @Volatile var lossPct = 0
    @Volatile var peer: String? = null
    @Volatile var lastRxMs = 0L
    @Volatile var playLevel = 0f
    @Volatile var queuedFrames = 0
    @Volatile var onStateChanged: (() -> Unit)? = null

    // Sisi Mic
    @Volatile var micRunning = false
    @Volatile var sent = 0L
    @Volatile var micLevel = 0f
    @Volatile var rttMs = -1
    @Volatile var lastPongMs = 0L
    @Volatile var remoteLoss = 0

    fun changeMuted(v: Boolean) {
        muted = v
        onStateChanged?.invoke()
    }
}

/**
 * Protokol UDP:
 *  AUDIO (Mic->Player): [K][1][seq hi][seq lo][PCM16 LE mono 48 kHz x 480]
 *  PING  (Mic->Player): [K][2][8 byte nanoTime]
 *  PONG  (Player->Mic): [K][3][8 byte nanoTime dikembalikan][1 byte persen paket hilang]
 */
object Proto {
    const val MAGIC: Byte = 0x4B
    const val AUDIO: Byte = 1
    const val PING: Byte = 2
    const val PONG: Byte = 3
    const val AUDIO_HEADER = 4
}
