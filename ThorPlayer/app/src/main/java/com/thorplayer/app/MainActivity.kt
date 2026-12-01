package com.thorplayer.app

import android.Manifest
import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.KeyEvent
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.google.common.util.concurrent.ListenableFuture

/**
 * Pantalla superior del Thor: portada, título y letra sincronizada.
 * Abre los controles en la otra pantalla; si solo hay una, los muestra debajo.
 */
class MainActivity : Activity() {

    private lateinit var album: ImageView
    private lateinit var mainTitle: TextView
    private lateinit var mainArtist: TextView
    private lateinit var lyricViews: List<TextView>

    private var controls: ControlsBinder? = null
    private var player: Player? = null
    private var future: ListenableFuture<MediaController>? = null

    private var lyrics: List<LrcLine> = emptyList()
    private var lyricsFor: String? = null
    private var artKey: Int? = null
    private val handler = Handler(Looper.getMainLooper())

    private val tick = object : Runnable {
        override fun run() {
            updateLyrics()
            handler.postDelayed(this, 250)
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refreshMeta(player)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        album = findViewById(R.id.album)
        mainTitle = findViewById(R.id.mainTitle)
        mainArtist = findViewById(R.id.mainArtist)
        lyricViews = listOf(
            findViewById(R.id.lyric0), findViewById(R.id.lyric1), findViewById(R.id.lyric2),
            findViewById(R.id.lyric3), findViewById(R.id.lyric4)
        )

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        var controlsElsewhere = hasOtherDisplay()
        if (controlsElsewhere && savedInstanceState == null) {
            controlsElsewhere = launchControlsOnOtherDisplay()
        }
        if (!controlsElsewhere) {
            // Una sola pantalla (o no se pudo usar la otra): controles integrados abajo.
            val inline = findViewById<View>(R.id.inlineControls)
            inline.visibility = View.VISIBLE
            controls = ControlsBinder(this, inline)
        }
    }

    @Suppress("DEPRECATION")
    private fun currentDisplayId(): Int = windowManager.defaultDisplay.displayId

    private fun otherDisplay(): Display? {
        val dm = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val mine = currentDisplayId()
        return dm.displays.firstOrNull { it.displayId != mine && it.state != Display.STATE_OFF }
    }

    private fun hasOtherDisplay(): Boolean = otherDisplay() != null

    /** Abre ControlsActivity en la segunda pantalla. Devuelve false si no hay otra pantalla o falla. */
    private fun launchControlsOnOtherDisplay(): Boolean {
        val other = otherDisplay() ?: return false
        return try {
            val options = ActivityOptions.makeBasic().setLaunchDisplayId(other.displayId)
            val intent = Intent(this, ControlsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent, options.toBundle())
            true
        } catch (e: Exception) {
            false
        }
    }

    override fun onStart() {
        super.onStart()
        applyTheme()
        controls?.applyTheme()
        future = PlayerConn.connect(this) { p ->
            player = p
            p.addListener(listener)
            controls?.attach(p)
            refreshMeta(p)
            handler.removeCallbacks(tick)
            handler.post(tick)
        }
    }

    override fun onStop() {
        handler.removeCallbacks(tick)
        controls?.detach()
        player?.removeListener(listener)
        player = null
        future?.let { MediaController.releaseFuture(it) }
        future = null
        super.onStop()
    }

    private fun applyTheme() {
        val bg = Prefs.bg(this)
        val accent = Prefs.accent(this).color
        window.decorView.setBackgroundColor(bg.bg)
        lyricViews[2].setTextColor(accent)
    }

    private fun refreshMeta(p: Player) {
        val md = p.mediaMetadata
        mainTitle.text = md.title ?: p.currentMediaItem?.mediaMetadata?.title ?: "Nada en reproducción"
        mainArtist.text = listOfNotNull(md.artist, md.albumTitle).joinToString(" · ")

        val art = md.artworkData
        val key = art?.contentHashCode()
        if (key != artKey) {
            artKey = key
            val bmp = art?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            if (bmp != null) album.setImageBitmap(bmp) else album.setImageResource(R.drawable.ic_album_placeholder)
        }

        val item = p.currentMediaItem
        val id = item?.mediaId
        if (id != lyricsFor) {
            lyricsFor = id
            lyrics = emptyList()
            val lrc = item?.mediaMetadata?.extras?.getString("lrc")
            if (lrc != null) {
                Thread {
                    val loaded = Lrc.load(this, lrc)
                    runOnUiThread {
                        if (lyricsFor == id) {
                            lyrics = loaded
                            updateLyrics()
                        }
                    }
                }.start()
            }
            updateLyrics()
        }
    }

    private fun updateLyrics() {
        val p = player
        if (lyrics.isEmpty()) {
            lyricViews.forEach { it.text = "" }
            if (p != null && p.mediaItemCount > 0) lyricViews[2].text = "Sin letra"
            return
        }
        val index = Lrc.indexAt(lyrics, p?.currentPosition ?: 0L)
        for (k in 0..4) {
            lyricViews[k].text = lyrics.getOrNull(index - 2 + k)?.text ?: ""
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0 &&
            controls?.handleKey(event.keyCode) == true
        ) return true
        return super.dispatchKeyEvent(event)
    }
}
