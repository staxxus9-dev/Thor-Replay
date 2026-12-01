package com.thorplayer.app

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

/** Ajustes: nube WebDAV, paleta de colores y audio (ecualizador). */
class SettingsActivity : Activity() {

    private lateinit var etUrl: EditText
    private lateinit var etUser: EditText
    private lateinit var etPass: EditText

    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val gray = Color.parseColor("#A3A9B5")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bg = Prefs.bg(this)
        val accent = Prefs.accent(this).color
        window.decorView.setBackgroundColor(bg.bg)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(32))
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(bg.bg)
            addView(col)
        }
        setContentView(scroll)

        col.addView(label("Ajustes", 24f, Color.WHITE, bold = true))

        // ---- Nube ----
        col.addView(section("Nube (WebDAV)"))
        etUrl = field("URL de la carpeta de música", Prefs.url(this), bg)
        etUser = field("Usuario", Prefs.user(this), bg)
        etPass = field("Contraseña", Prefs.pass(this), bg, password = true)
        col.addView(etUrl)
        col.addView(etUser)
        col.addView(etPass)
        col.addView(button("Abrir biblioteca", bg.surface2) {
            saveCloud()
            startActivity(Intent(this, LibraryActivity::class.java))
        })

        // ---- Apariencia ----
        col.addView(section("Color de acento · ${Prefs.accent(this).name}"))
        val accentRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Prefs.accents.forEachIndexed { i, a ->
            val swatch = View(this).apply {
                contentDescription = a.name
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(a.color)
                    if (i == Prefs.accentIndex(this@SettingsActivity)) setStroke(dp(3), Color.WHITE)
                }
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(14) }
                setOnClickListener {
                    saveCloud()
                    Prefs.setAccent(this@SettingsActivity, i)
                    recreate()
                }
            }
            accentRow.addView(swatch)
        }
        col.addView(accentRow)

        col.addView(section("Fondo · ${Prefs.bg(this).name}"))
        val bgRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        Prefs.bgs.forEachIndexed { i, b ->
            val chip = TextView(this).apply {
                text = b.name
                setTextColor(Color.WHITE)
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    setColor(b.bg)
                    cornerRadius = dp(12).toFloat()
                    setStroke(dp(3), if (i == Prefs.bgIndex(this@SettingsActivity)) Color.WHITE else Color.parseColor("#3A3F4B"))
                }
                layoutParams = LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(10) }
                setOnClickListener {
                    saveCloud()
                    Prefs.setBg(this@SettingsActivity, i)
                    recreate()
                }
            }
            bgRow.addView(chip)
        }
        col.addView(bgRow)

        // ---- Audio ----
        col.addView(section("Ecualizador"))
        val gains = Prefs.eq(this)
        val bars = ArrayList<SeekBar>()
        val values = ArrayList<TextView>()

        val presets = listOf(
            "Plano" to intArrayOf(0, 0, 0, 0, 0),
            "Graves" to intArrayOf(5, 3, 0, 0, 0),
            "Voces" to intArrayOf(-1, 0, 3, 2, -1),
            "Agudos" to intArrayOf(0, 0, 0, 3, 5)
        )
        val presetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        presets.forEach { (name, g) ->
            presetRow.addView(TextView(this).apply {
                text = name
                setTextColor(Color.WHITE)
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(16), 0, dp(16), 0)
                background = rounded(bg.surface2, dp(20))
                layoutParams = LinearLayout.LayoutParams(wrap, dp(40)).apply { marginEnd = dp(10) }
                setOnClickListener {
                    for (i in 0..4) {
                        gains[i] = g[i]
                        bars[i].progress = g[i] + 6
                        values[i].text = db(g[i])
                    }
                    Prefs.setEq(this@SettingsActivity, gains)
                    AudioFx.apply(this@SettingsActivity)
                }
            })
        }
        col.addView(presetRow)

        val freqs = listOf("60 Hz", "230 Hz", "910 Hz", "3,6 kHz", "14 kHz")
        for (i in 0..4) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(8) }
            }
            row.addView(label(freqs[i], 14f, gray).apply { layoutParams = LinearLayout.LayoutParams(dp(64), wrap) })
            val bar = SeekBar(this).apply {
                max = 12
                progress = gains[i] + 6
                progressTintList = android.content.res.ColorStateList.valueOf(accent)
                thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, wrap, 1f)
            }
            val value = label(db(gains[i]), 14f, Color.WHITE, bold = true).apply {
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(dp(56), wrap)
            }
            bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    gains[i] = p - 6
                    value.text = db(gains[i])
                    Prefs.setEq(this@SettingsActivity, gains)
                    AudioFx.apply(this@SettingsActivity)
                }

                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
            bars.add(bar)
            values.add(value)
            row.addView(bar)
            row.addView(value)
            col.addView(row)
        }

        val boost = Switch(this).apply {
            text = "Reforzar volumen (+6 dB)"
            setTextColor(Color.WHITE)
            textSize = 16f
            isChecked = Prefs.boost(this@SettingsActivity)
            layoutParams = LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(18) }
            setOnCheckedChangeListener { _, on ->
                Prefs.setBoost(this@SettingsActivity, on)
                AudioFx.apply(this@SettingsActivity)
            }
        }
        col.addView(boost)
    }

    override fun onPause() {
        saveCloud()
        super.onPause()
    }

    private fun saveCloud() {
        Prefs.setCloud(this, etUrl.text.toString().trim(), etUser.text.toString().trim(), etPass.text.toString())
    }

    private fun db(v: Int): String = (if (v > 0) "+" else "") + v + " dB"

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius.toFloat()
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun section(text: String) = label(text, 16f, gray, bold = true).apply {
        layoutParams = LinearLayout.LayoutParams(match, wrap).apply {
            topMargin = dp(26)
            bottomMargin = dp(10)
        }
    }

    private fun field(hint: String, value: String, bg: Bg, password: Boolean = false) = EditText(this).apply {
        setText(value)
        this.hint = hint
        setTextColor(Color.WHITE)
        setHintTextColor(Color.parseColor("#7A8190"))
        textSize = 15f
        isSingleLine = true
        inputType = if (password) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }
        background = rounded(bg.surface, dp(12))
        setPadding(dp(14), dp(12), dp(14), dp(12))
        layoutParams = LinearLayout.LayoutParams(match, wrap).apply { topMargin = dp(8) }
    }

    private fun button(text: String, color: Int, onClick: () -> Unit) = TextView(this).apply {
        this.text = text
        setTextColor(Color.WHITE)
        textSize = 15f
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        background = rounded(color, dp(12))
        layoutParams = LinearLayout.LayoutParams(match, dp(48)).apply { topMargin = dp(12) }
        setOnClickListener { onClick() }
    }
}
