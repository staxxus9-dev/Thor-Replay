package com.thorplayer.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import com.google.common.util.concurrent.ListenableFuture
import java.io.File

/** Explorador de la carpeta WebDAV y de las canciones descargadas. */
class LibraryActivity : Activity() {

    private companion object {
        const val DIR = 0
        const val SONG = 1
        const val LOCAL_ROOT = 2
        const val LOCAL_SONG = 3
        const val LOCAL = "local:"
    }

    private data class Row(val label: String, val kind: Int, val url: String, val lrc: String? = null)

    private lateinit var header: TextView
    private lateinit var list: ListView

    private val stack = ArrayList<String>()
    private var current = ""
    private var rows: List<Row> = emptyList()
    private var controller: MediaController? = null
    private var future: ListenableFuture<MediaController>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bg = Prefs.bg(this)
        window.decorView.setBackgroundColor(bg.bg)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg.bg)
            setPadding(dp(20), dp(16), dp(20), dp(8))
        }
        header = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(4), dp(4), dp(4), dp(2))
        }
        val hint = TextView(this).apply {
            text = "Toca para reproducir · mantén pulsado para descargar"
            setTextColor(Color.parseColor("#A3A9B5"))
            textSize = 12f
            setPadding(dp(4), 0, dp(4), dp(8))
        }
        list = ListView(this).apply {
            divider = null
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        root.addView(header)
        root.addView(hint)
        root.addView(list)
        setContentView(root)

        list.setOnItemClickListener { _, _, pos, _ -> onRowClick(pos) }
        list.setOnItemLongClickListener { _, _, pos, _ ->
            val r = rows[pos]
            if (r.kind == SONG) {
                Downloader.download(this, r.url, r.lrc)
                true
            } else false
        }

        val url = Prefs.url(this)
        if (url.isBlank()) {
            header.text = "Falta configurar la nube"
            Toast.makeText(this, "Escribe la URL WebDAV en Ajustes", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, SettingsActivity::class.java))
        } else {
            open(url)
        }
    }

    override fun onStart() {
        super.onStart()
        future = PlayerConn.connect(this) { controller = it }
    }

    override fun onStop() {
        controller = null
        future?.let { MediaController.releaseFuture(it) }
        future = null
        super.onStop()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (stack.isNotEmpty()) {
            val prev = stack.removeAt(stack.lastIndex)
            if (prev == LOCAL) openLocal() else open(prev)
        } else {
            super.onBackPressed()
        }
    }

    private fun onRowClick(pos: Int) {
        val r = rows[pos]
        when (r.kind) {
            DIR -> {
                stack.add(current)
                open(r.url)
            }
            LOCAL_ROOT -> {
                stack.add(current)
                openLocal()
            }
            else -> play(r)
        }
    }

    private fun open(url: String) {
        current = url
        header.text = "Cargando…"
        Thread {
            try {
                val entries = WebDav.list(this, url)
                val dirs = entries.filter { it.isDir }.sortedBy { it.name.lowercase() }
                val songs = entries.filter { !it.isDir && WebDav.isAudio(it.name) }
                    .sortedBy { it.name.lowercase() }
                val lrcByName = entries.filter { it.name.endsWith(".lrc", ignoreCase = true) }
                    .associateBy { it.name.substringBeforeLast('.').lowercase() }

                val isRoot = url == Prefs.url(this)
                val built = ArrayList<Row>()
                if (isRoot) built.add(Row("Descargadas (sin conexión)", LOCAL_ROOT, LOCAL))
                dirs.forEach { built.add(Row(it.name + "/", DIR, it.url)) }
                songs.forEach {
                    built.add(
                        Row(it.name, SONG, it.url, lrcByName[it.name.substringBeforeLast('.').lowercase()]?.url)
                    )
                }
                val title = if (isRoot) "Mi nube" else (Uri.parse(url).lastPathSegment ?: "Carpeta")
                runOnUiThread { show(title, built) }
            } catch (e: Exception) {
                runOnUiThread {
                    header.text = "No se pudo abrir: ${e.message}"
                    show(header.text.toString(), emptyList())
                }
            }
        }.start()
    }

    private fun openLocal() {
        current = LOCAL
        val files = Downloader.dir(this).listFiles()
            ?.filter { WebDav.isAudio(it.name) }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
        val built = files.map { f ->
            val lrc = File(f.parentFile, f.nameWithoutExtension + ".lrc")
            Row(f.name, LOCAL_SONG, Uri.fromFile(f).toString(), if (lrc.exists()) Uri.fromFile(lrc).toString() else null)
        }
        show("Descargadas", built)
    }

    private fun show(title: String, built: List<Row>) {
        header.text = title
        rows = built
        val labels = built.map { it.label }
        list.adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.setTextColor(Color.parseColor("#F2F3F5"))
                v.textSize = 16f
                v.gravity = Gravity.CENTER_VERTICAL
                v.setPadding(dp(8), dp(12), dp(8), dp(12))
                return v
            }
        }
    }

    private fun play(selected: Row) {
        val c = controller
        if (c == null) {
            Toast.makeText(this, "Conectando con el reproductor…", Toast.LENGTH_SHORT).show()
            return
        }
        val songs = rows.filter { it.kind == SONG || it.kind == LOCAL_SONG }
        val items = songs.map { r ->
            val extras = Bundle()
            if (r.lrc != null) extras.putString("lrc", r.lrc)
            MediaItem.Builder()
                .setMediaId(r.url)
                .setUri(r.url)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(r.label.substringBeforeLast('.'))
                        .setExtras(extras)
                        .build()
                )
                .build()
        }
        c.setMediaItems(items, songs.indexOf(selected).coerceAtLeast(0), 0L)
        c.prepare()
        c.play()
        finish()
    }
}
