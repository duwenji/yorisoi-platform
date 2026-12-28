package io.github.duwenji.yorisoi.kit.voice

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import java.io.File

/** Plays one recorded clip at a time for [Speaker], on the main thread; a file that can't be played ends at once. */
internal class ClipPlayer(private val attributes: AudioAttributes, private val isCurrent: (String) -> Boolean, private val ended: (String) -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null

    fun play(id: String, file: File) {
        main.post {
            if (!isCurrent(id)) return@post
            release()
            val p = MediaPlayer()
            player = p
            val done = {
                if (player === p) {
                    release()
                    ended(id)
                }
            }
            try {
                p.setAudioAttributes(attributes)
                p.setDataSource(file.path)
                p.setOnCompletionListener { done() }
                p.setOnErrorListener { _, _, _ -> done(); true }
                p.setOnPreparedListener { it.start() }
                p.prepareAsync()
                // The voice waits for the clip: one that never reports its end must not silence it for good.
                main.postDelayed({ done() }, MAX_MS)
            } catch (e: Exception) {
                done()
            }
        }
    }

    fun stop() {
        if (Looper.myLooper() == Looper.getMainLooper()) release() else main.post { release() }
    }

    private fun release() {
        player?.release()
        player = null
    }

    private companion object {
        /** Clips are 30 seconds at most (REQ-STUDIO D-16). */
        const val MAX_MS = 40_000L
    }
}
