package com.thorplayer.app

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.widget.ImageButton
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.Player

/**
 * Conecta la vista de controles (view_controls.xml) con el reproductor.
 * Se usa en la pantalla inferior y, si solo hay una pantalla, integrada en la principal.
 */
class ControlsBinder(private val act: Activity, root: View) {

    private val cloud: TextView = root.findViewById(R.id.cloudLabel)
    private val btnSettings: ImageButton = root.findViewById(R.id.btnSettings)
    private val btnDownload: ImageButton = root.findViewById(R.id.btnDownload)
    private val title: TextView = root.findViewById(R.id.songTitle)
    private val artist: TextView = root.findViewById(R.id.songArtist)
    private val seek: SeekBar = root.findViewById(R.id.seek)
    private val elapsed: TextView = root.findViewById(R.id.elapsed)
    private val remaining: TextView = root.findViewById(R.id.remaining)
    private val prev: ImageButton = root.findViewById(R.id.btnPrev)
    private val play: ImageButton = root.findViewById(R.id.btnPlay)
    private val next: ImageButton = root.findViewById(R.id.btnNext)

    private var player: Player? = null
    private var dragging = false
    private val handler = Handler(Looper.getMainLooper())

    private val tick = object : Runnable {
        override fun run() {
            refreshProgress()
            handler.postDelayed(this, 250)
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refreshState()
        }
    }

    init {
        cloud.setOnClickListener { act.startActivity(Intent(act, LibraryActivity::class.java)) }
        btnSettings.setOnClickListener { act.startActivity(Intent(act, SettingsActivity::class.java)) }
        btnDownload.setOnClickListener { downloadCurrent() }
        prev.setOnClickListener { player?.seekToPrevious() }
        next.setOnClickListener { player?.seekToNext() }
        play.setOnClickListener { togglePlay() }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) elapsed.text = fmt(progress.toLong())
            }

            override fun onStartTrackingTouch(bar: SeekBar) {
                dragging = true
            }

            override fun onStopTrackingTouch(bar: SeekBar) {
                dragging = false
                player?.seekTo(bar.progress.toLong())
            }
        })
    }

    fun applyTheme() {
        val accent = Prefs.accent(act).color
        val bg = Prefs.bg(act)
        act.window.decorView.setBackgroundColor(bg.bg)
        val surface2 = ColorStateList.valueOf(bg.surface2)
        for (b in listOf(prev, next, btnSettings, btnDownload)) b.backgroundTintList = surface2
        play.backgroundTintList = ColorStateList.valueOf(accent)
        seek.progressTintList = ColorStateList.valueOf(accent)
        seek.progressBackgroundTintList = surface2
        seek.thumbTintList = ColorStateList.valueOf(Color.parseColor("#F2F3F5"))
        val url = Prefs.url(act)
        cloud.text = if (url.isBlank()) "Configura tu nube" else (Uri.parse(url).host ?: "Nube") + " · WebDAV"
    }

    fun attach(p: Player) {
        player = p
        p.addListener(listener)
        refreshState()
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    fun detach() {
        handler.removeCallbacks(tick)
        player?.removeListener(listener)
        player = null
    }

    /** Atajos de los botones físicos: L1 anterior, A pausa, R1 siguiente, X descargar. */
    fun handleKey(code: Int): Boolean = when (code) {
        KeyEvent.KEYCODE_BUTTON_L1 -> {
            player?.seekToPrevious()
            true
        }
        KeyEvent.KEYCODE_BUTTON_R1 -> {
            player?.seekToNext()
            true
        }
        KeyEvent.KEYCODE_BUTTON_A -> {
            togglePlay()
            true
        }
        KeyEvent.KEYCODE_BUTTON_X -> {
            downloadCurrent()
            true
        }
        else -> false
    }

    private fun togglePlay() {
        val p = player ?: return
        if (p.mediaItemCount == 0) {
            act.startActivity(Intent(act, LibraryActivity::class.java))
        } else if (p.isPlaying) {
            p.pause()
        } else {
            p.play()
        }
    }

    private fun downloadCurrent() {
        val item = player?.currentMediaItem ?: return
        val url = item.mediaId
        if (!url.startsWith("http")) {
            Toast.makeText(act, "Esta canción ya está en tu dispositivo", Toast.LENGTH_SHORT).show()
            return
        }
        Downloader.download(act, url, item.mediaMetadata.extras?.getString("lrc"))
    }

    private fun refreshState() {
        val p = player ?: return
        val md = p.mediaMetadata
        title.text = md.title ?: p.currentMediaItem?.mediaMetadata?.title ?: "Nada en reproducción"
        artist.text = md.artist ?: ""
        play.setImageResource(if (p.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
    }

    private fun refreshProgress() {
        val p = player ?: return
        if (dragging) return
        val pos = p.currentPosition.coerceAtLeast(0)
        val dur = p.duration
        if (dur > 0) {
            seek.max = dur.toInt()
            seek.progress = pos.toInt().coerceAtMost(seek.max)
            remaining.text = "-" + fmt((dur - pos).coerceAtLeast(0))
        } else {
            seek.max = 1
            seek.progress = 0
            remaining.text = "--:--"
        }
        elapsed.text = fmt(pos)
    }

    private fun fmt(ms: Long): String {
        val total = ms / 1000
        return String.format("%02d:%02d", total / 60, total % 60)
    }
}
