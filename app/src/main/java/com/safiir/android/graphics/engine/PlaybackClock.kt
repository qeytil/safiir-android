package com.safiir.android.graphics.engine

class PlaybackClock {

    private val lock = Any()
    private var playing = false
    private var baseMs = 0
    private var startedNanos = 0L

    fun play() {
        synchronized(lock) {
            if (!playing) {
                playing = true
                startedNanos = System.nanoTime()
            }
        }
    }

    fun pause() {
        synchronized(lock) {
            if (playing) {
                baseMs = elapsedLocked(Int.MAX_VALUE)
                playing = false
            }
        }
    }

    fun seek(ms: Int) {
        synchronized(lock) {
            baseMs = ms.coerceAtLeast(0)
            startedNanos = System.nanoTime()
        }
    }

    fun isPlaying(): Boolean = synchronized(lock) { playing }

    fun currentMs(durationMs: Int): Int = synchronized(lock) { elapsedLocked(durationMs) }

    private fun elapsedLocked(durationMs: Int): Int {
        val raw = if (playing) {
            baseMs + ((System.nanoTime() - startedNanos) / 1_000_000L).toInt()
        } else {
            baseMs
        }
        if (durationMs in 1..Int.MAX_VALUE - 1 && raw >= durationMs) {
            playing = false
            baseMs = durationMs
            return durationMs
        }
        return raw
    }
}
