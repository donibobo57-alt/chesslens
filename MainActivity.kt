package com.chesslens

import android.app.*
import android.content.*
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.projection.*
import android.os.*
import android.provider.Settings
import android.transition.TransitionManager
import android.view.*
import android.widget.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.File
import java.lang.reflect.Modifier
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Suppress("DEPRECATION")
class MainActivity : Activity() {
    private val jobs = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val repo by lazy { SettingsRepository(this) }
    private lateinit var page: LinearLayout
    private lateinit var start: Button
    private lateinit var note: TextView
    private val c: Context get() = this

    private fun dp(i: Int) = (i * resources.displayMetrics.density).toInt()

    // ---------- Thème ----------
    private val palette = listOf(
        "Lagon" to 0xff66e6ca.toInt(), "Iris" to 0xffbea4ff.toInt(),
        "Braise" to 0xffffab7b.toInt(), "Glacier" to 0xff85cbff.toInt()
    )
    private val themePrefs by lazy { getSharedPreferences("palette", 0) }
    private val themeIndex get() = themePrefs.getInt("choice", 0).coerceIn(0, 3)
    private val ui by lazy { getSharedPreferences("ui", 0) }
    private var cur: LensSettings? = null
    private val open = mutableSetOf<String>()
    private var first = true

    private val accent get() = themePrefs.getInt("custom", 0).let { if (it != 0) it else palette[themeIndex].second }
    private val ink = 0xfff2f5f8.toInt()
    private val muted = 0xff8d98a6.toInt()
    private val night = 0xff0a1018.toInt()
    private val card = 0xd9131a24.toInt()
    private val chip = 0xff1a2330.toInt()

    private fun soft(a: Int) = Color.argb(a, Color.red(accent), Color.green(accent), Color.blue(accent))
    private fun mix(col: Int, t: Float) = Color.rgb(
        (Color.red(col) + (255 - Color.red(col)) * t).toInt(),
        (Color.green(col) + (255 - Color.green(col)) * t).toInt(),
        (Color.blue(col) + (255 - Color.blue(col)) * t).toInt()
    )
    private fun rounded(col: Int, r: Int, stroke: Int = 0) = GradientDrawable().apply {
        setColor(col); cornerRadius = dp(r).toFloat(); if (stroke != 0) setStroke(dp(1), stroke)
    }
    private fun press(d: GradientDrawable) = RippleDrawable(ColorStateList.valueOf(0x33ffffff), d, null)
    private fun motion() = ui.getBoolean("motion", true)
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    private fun medium(bold: Boolean = false) = Typeface.create("sans-serif-medium", if (bold) Typeface.BOLD else Typeface.NORMAL)

    private fun title() = (ui.getString("title", "") ?: "").ifBlank { if (Edition.pro(this)) "ChessLens Pro" else "ChessLens" }
    private fun redraw() { jobs.launch { render(repo.flow.first()) } }
    private fun pick(id: Int) { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), id) }

    // ---------- Dialogues ----------
    private fun askTitle() {
        val input = EditText(this).apply { setText(ui.getString("title", "")); setSingleLine(true) }
        AlertDialog.Builder(this).setTitle("Titre de l'app").setView(input)
            .setPositiveButton("OK") { _, _ -> ui.edit().putString("title", input.text.toString().trim()).apply(); redraw() }
            .setNegativeButton("Annuler", null).show()
    }

    private fun askColor() {
        val input = EditText(this).apply { hint = "#66E6CA"; setSingleLine(true) }
        AlertDialog.Builder(this).setTitle("Couleur perso (code hex)").setView(input)
            .setPositiveButton("OK") { _, _ ->
                val col = runCatching { Color.parseColor(input.text.toString().trim().let { if (it.startsWith("#")) it else "#$it" }) }.getOrNull()
                if (col != null) {
                    themePrefs.edit().putInt("custom", col or (0xff shl 24)).apply()
                    jobs.launch { repo.update { it.copy(accent = accent) }; render(repo.flow.first()) }
                } else toast("Code couleur invalide")
            }
            .setNegativeButton("Annuler", null).show()
    }

    private fun selectTheme(index: Int) {
        themePrefs.edit().putInt("choice", index).putInt("custom", 0).apply()
        jobs.launch { repo.update { it.copy(accent = accent) }; render(repo.flow.first()) }
    }

    // ---------- Sauvegardes ----------
    private fun backupNow() {
        jobs.launch {
            val done = withContext(Dispatchers.IO) { Backups.save(this@MainActivity, repo.flow.first(), true) }
            toast(if (done) "Sauvegarde créée" else "Déjà à jour")
            render(repo.flow.first())
        }
    }

    private fun askRestore() {
        val list = Backups.files(this)
        if (list.isEmpty()) { toast("Aucune sauvegarde pour l'instant"); return }
        AlertDialog.Builder(this).setTitle("Restaurer une sauvegarde")
            .setItems(list.map { Backups.label(it) }.toTypedArray()) { _, i ->
                AlertDialog.Builder(this).setTitle("Restaurer cette version ?")
                    .setMessage("Tes réglages actuels seront sauvegardés avant, tu pourras revenir en arrière.")
                    .setPositiveButton("Restaurer") { _, _ -> restore(list[i].readText()) }
                    .setNegativeButton("Annuler", null).show()
            }
            .setNegativeButton("Fermer", null).show()
    }

    private fun restore(text: String) {
        jobs.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { Backups.restore(this@MainActivity, repo, text) }.getOrDefault(false) }
            toast(if (ok) "Réglages restaurés" else "Fichier de sauvegarde invalide")
            render(repo.flow.first())
        }
    }

    // ---------- Composants ----------
    private fun gradient() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(Color.rgb(Color.red(accent) / 3, Color.green(accent) / 3, Color.blue(accent) / 3), 0xe6171f2a.toInt(), 0xe610151e.toInt())
    ).apply { cornerRadius = dp(26).toFloat(); setStroke(dp(1), soft(90)) }

    private fun label(t: String, size: Float = 15f, heavy: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(if (heavy) ink else muted)
        if (heavy) typeface = medium(true)
        setLineSpacing(0f, 1.12f)
        setPadding(dp(6), dp(6), dp(6), dp(6))
    }

    private fun stack() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun add(view: View) { page.addView(view, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }) }

    private fun button(t: String, primary: Boolean = false, click: () -> Unit) = Button(this).apply {
        text = t; isAllCaps = false; stateListAnimator = null
        minHeight = dp(if (primary) 58 else 50); textSize = if (primary) 17f else 15f; typeface = medium()
        background = press(
            if (primary) GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(accent, mix(accent, .3f))).apply { cornerRadius = dp(20).toFloat() }
            else rounded(chip, 16, soft(40))
        )
        setTextColor(if (primary) 0xff06141a.toInt() else ink)
        setOnClickListener { click() }
    }

    private fun swatch(name: String, col: Int, on: Boolean, click: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(4))
        val dot = View(c).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(col)
                if (on) setStroke(dp(3), Color.WHITE) else setStroke(dp(1), 0x33ffffff)
            }
        }
        addView(dot, LinearLayout.LayoutParams(dp(40), dp(40)))
        addView(TextView(c).apply { text = name; textSize = 11f; setTextColor(if (on) ink else muted); gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0) })
        setOnClickListener { click() }
    }

    private fun group(key: String, t: String, sub: String, fill: LinearLayout.() -> Unit) {
        val body = stack().apply { setPadding(dp(16), dp(2), dp(16), dp(16)); fill() }
        val chevron = TextView(c).apply { textSize = 20f; setTextColor(accent) }
        val head = LinearLayout(c).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(18), dp(14), dp(18), dp(14))
            background = press(rounded(Color.TRANSPARENT, 24))
            addView(stack().apply {
                addView(TextView(c).apply { text = t; textSize = 17f; setTextColor(ink); typeface = medium(true) })
                addView(TextView(c).apply { text = sub; textSize = 12.5f; setTextColor(muted); setPadding(0, dp(2), 0, 0) })
            }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(chevron)
        }
        fun sync() { val on = key in open; body.visibility = if (on) View.VISIBLE else View.GONE; chevron.text = if (on) "⌄" else "›" }
        head.setOnClickListener {
            if (motion()) TransitionManager.beginDelayedTransition(page)
            if (!open.add(key)) open.remove(key)
            sync()
        }
        add(stack().apply { background = rounded(card, 24, soft(36)); addView(head); addView(body) })
        sync()
    }

    private fun LinearLayout.toggle(t: String, on: Boolean, change: (Boolean) -> Unit) {
        addView(Switch(this@MainActivity).apply {
            text = t; textSize = 15f; minHeight = dp(52); setTextColor(ink); isChecked = on
            val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            thumbTintList = ColorStateList(states, intArrayOf(accent, 0xff8d98a6.toInt()))
            trackTintList = ColorStateList(states, intArrayOf(soft(110), 0xff2a3442.toInt()))
            setOnCheckedChangeListener { _, v -> change(v) }
        })
    }

    private fun LinearLayout.slider(t: String, v: Int, low: Int, high: Int, step: Int, change: (Int) -> Unit) {
        val value = TextView(c).apply { text = "$v"; textSize = 15f; setTextColor(accent); typeface = medium(true) }
        addView(LinearLayout(c).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(label(t), LinearLayout.LayoutParams(0, -2, 1f)); addView(value)
        })
        addView(SeekBar(this@MainActivity).apply {
            max = (high - low) / step; progress = (v - low) / step; minimumHeight = dp(44)
            progressTintList = ColorStateList.valueOf(accent); thumbTintList = ColorStateList.valueOf(accent)
            progressBackgroundTintList = ColorStateList.valueOf(0xff2a3442.toInt())
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStartTrackingTouch(bar: SeekBar) {}
                override fun onProgressChanged(bar: SeekBar, pos: Int, user: Boolean) { value.text = "${low + pos * step}" }
                override fun onStopTrackingTouch(bar: SeekBar) { change(low + bar.progress * step) }
            })
        })
    }

    private fun save(change: (LensSettings) -> LensSettings) { jobs.launch { repo.update(change) } }

    // ---------- Cycle de vie ----------
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.statusBarColor = night; window.navigationBarColor = night
        val root = ScrollView(this).apply { setBackgroundColor(night); isVerticalScrollBarEnabled = false }
        page = stack().apply { setPadding(dp(18), dp(36), dp(18), dp(56)) }
        root.addView(page); setContentView(root)
        jobs.launch { repo.migrate(); render(repo.flow.first()) }
    }

    private fun render(s: LensSettings) {
        page.removeAllViews()
        cur = s

        // En-tête
        add(LinearLayout(c).apply {
            gravity = Gravity.CENTER_VERTICAL; setPadding(dp(6), 0, dp(6), dp(6))
            setOnClickListener { askTitle() }
            addView(TextView(c).apply { text = "♞"; textSize = 36f; setTextColor(accent); setPadding(0, 0, dp(12), 0) })
            addView(TextView(c).apply { text = title(); textSize = 28f; setTextColor(ink); typeface = medium(true) })
        })

        // Raccourcis de personnalisation
        add(LinearLayout(c).apply {
            listOf<Pair<String, () -> Unit>>("Fond" to { pick(7) }, "Icône" to { pick(8) }, "Titre" to { askTitle() }).forEachIndexed { i, (n, a) ->
                addView(button(n) { a() }.apply { textSize = 14f; setPadding(0, 0, 0, 0) },
                    LinearLayout.LayoutParams(0, -2, 1f).apply { if (i < 2) marginEnd = dp(8) })
            }
        })

        // Couleurs
        add(stack().apply {
            background = rounded(card, 24, soft(36)); setPadding(dp(12), dp(12), dp(12), dp(8))
            addView(label("Couleur d'accent", 13f))
            addView(LinearLayout(c).apply {
                val custom = themePrefs.getInt("custom", 0)
                palette.forEachIndexed { i, (n, col) ->
                    addView(swatch(n, col, custom == 0 && i == themeIndex) { selectTheme(i) }, LinearLayout.LayoutParams(0, -2, 1f))
                }
                addView(swatch("Perso", if (custom != 0) custom else 0xff2a3442.toInt(), custom != 0) { askColor() }, LinearLayout.LayoutParams(0, -2, 1f))
            })
        })

        // Moteur
        add(stack().apply {
            background = gradient(); setPadding(dp(18), dp(16), dp(18), dp(16))
            addView(label("Moteur sur l'appareil", 13f).apply { setTextColor(accent) })
            addView(label("ChessLens Human 1.0", 23f, true))
            addView(label("Analyse de position avec des choix proches d'un humain."))
            addView(MistakeLevel(this@MainActivity) {})
            addView(label("Probabilité d'un coup plus faible quand une alternative correcte existe. S'applique aux flèches et au jeu automatique.", 13f))
        })

        note = label("").apply { gravity = Gravity.CENTER }; add(note)
        start = button("Démarrer la session", true) { begin() }; add(start); refresh()

        group("analysis", "Analyse", "Force, profondeur, suggestions") {
            toggle("Pleine puissance", s.unlimited) { v -> save { it.copy(unlimited = v) } }
            slider("Force", s.elo, 1350, 2850, 50) { v -> save { it.copy(elo = v, unlimited = false) } }
            slider("Profondeur", s.depth, 1, 20, 1) { v -> save { it.copy(depth = v) } }
            slider("Temps en ms", s.time, 100, 2000, 100) { v -> save { it.copy(time = v) } }
            slider("Suggestions", s.candidates, 1, 3, 1) { v -> save { it.copy(candidates = v) } }
            toggle("Évaluation", s.evaluation) { v -> save { it.copy(evaluation = v) } }
            toggle("Noir en bas", s.boardBlack) { v -> save { it.copy(black = v, boardBlack = v) } }
        }

        group("look", "Apparence", "Flèches, grille, fond, animations") {
            toggle("Animations", s.motion) { v -> ui.edit().putBoolean("motion", v).apply(); save { it.copy(motion = v) } }
            slider("Opacité des flèches", (s.opacity * 100).toInt().coerceIn(45, 75), 45, 75, 5) { v -> save { it.copy(opacity = v / 100f) } }
            slider("Épaisseur des flèches", s.thickness.toInt(), 2, 12, 1) { v -> save { it.copy(thickness = v.toFloat()) } }
            toggle("Contour de l'échiquier", s.outline) { v -> save { it.copy(outline = v) } }
            toggle("Grille", s.grid) { v -> save { it.copy(grid = v) } }
            slider("Taille de l'icône", s.iconSize, 28, 64, 2) { v -> save { it.copy(iconSize = v) } }
            slider("Assombrir le fond", ui.getInt("dim", 40), 0, 80, 10) { v -> ui.edit().putInt("dim", v).apply(); cur?.let { applyWall(it) } }
            addView(button("Réinitialiser le thème") {
                ui.edit().remove("title").remove("dim").apply()
                save { it.copy(wallpaper = "", mascot = "", iconSize = 38) }; selectTheme(0)
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }

        val count = Backups.files(this).size
        group("backup", "Sauvegardes", if (count == 0) "Automatiques, sans compte" else "$count sur ce téléphone, sans compte") {
            addView(label("Tes réglages sont sauvegardés automatiquement sur ce téléphone quand tu quittes l'app. Aucun compte nécessaire.", 13f))
            for ((name, act) in listOf<Pair<String, () -> Unit>>(
                "Sauvegarder maintenant" to { backupNow() },
                "Restaurer une sauvegarde" to { askRestore() },
                "Exporter vers un fichier" to { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "ChessLens-reglages.json"), 5) },
                "Importer un fichier" to { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), 6) },
                "Partager ou importer des réglages" to { ConfigFiles.open(this@MainActivity) }
            )) addView(button(name) { act() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        }

        group("help", "Aide", "Démarrage, accessibilité, licences") {
            addView(label("Démarre une session, puis ouvre un échiquier. Touche Lens pour régler l'échiquier et les pièces. Arrête le partage d'écran depuis la notification."))
            addView(label("L'entraînement contre bot utilise l'accessibilité pour les appuis. Appuie deux fois sur Volume + pour arrêter les coups automatiques."))
            addView(button("Réglages d'accessibilité") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
            toggle("Promotion en dame", s.queenOnly) { v -> save { it.copy(queenOnly = v) } }
            if (Edition.pro(this@MainActivity)) slider("Limite de parties (0 = illimité)", s.nightLimit, 0, 50, 1) { v -> save { it.copy(nightLimit = v) } }
            addView(button("Exporter le code source et les licences") {
                startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip").putExtra(Intent.EXTRA_TITLE, "ChessLens-source.zip"), 4)
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            addView(label("ChessLens 1.0.5.4, inclut Stockfish 19 sous GPLv3", 13f))
        }

        applyWall(s)

        if (first) {
            first = false
            if (motion()) {
                page.alpha = 0f; page.translationY = dp(14).toFloat()
                page.animate().alpha(1f).translationY(0f).setDuration(360).start()
            }
        }
    }

    private fun applyWall(s: LensSettings) {
        val root = page.parent as? ScrollView ?: return
        if (s.wallpaper.isEmpty()) { root.setBackgroundColor(night); return }
        jobs.launch {
            val bmp = withContext(Dispatchers.IO) { runCatching { Winter.image(this@MainActivity, s.wallpaper, 1600) }.getOrNull() }
            if (bmp != null) {
                val d = android.graphics.drawable.BitmapDrawable(resources, bmp)
                d.setColorFilter(Color.argb(ui.getInt("dim", 40) * 255 / 100, 0, 0, 0), PorterDuff.Mode.SRC_ATOP)
                root.background = d
            }
        }
    }

    private fun refresh() {
        if (!::start.isInitialized) return
        val running = SessionState.status.value.running
        start.text = if (running) "Terminer la session" else if (!Settings.canDrawOverlays(this)) "Autoriser le Lens flottant" else "Démarrer la session"
        note.text = if (running) SessionState.status.value.message else if (!Settings.canDrawOverlays(this)) "Autorise Lens à dessiner les flèches sur l'échiquier." else "L'analyse d'écran se fait sur ce téléphone."
    }

    override fun onResume() { super.onResume(); refresh(); Edition.r
