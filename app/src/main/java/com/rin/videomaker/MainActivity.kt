package com.rin.videomaker

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.util.LruCache
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.Executors
import kotlin.math.roundToInt

private const val PICK_MEDIA = 1
private const val PICK_MUSIC = 2
private const val CHECK_FILE = 3
private val TABS = listOf("Клип", "Переходы", "Эффекты", "Музыка", "Текст", "Кадр")

class MainActivity : Activity(), TextureView.SurfaceTextureListener {
    private lateinit var project: Project
    private lateinit var player: Player
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val thumbs = LruCache<String, Bitmap>(120)

    private lateinit var theme: Theme
    private var fontIndex = 0
    private var tab = 0
    private var selected = 0
    private var trCategory = 0
    private var fxCategory = 0

    private lateinit var previewBox: FrameLayout
    private lateinit var texture: TextureView
    private var surface: Surface? = null
    private var surfaceW = 0
    private var surfaceH = 0
    private lateinit var emptyHint: TextView
    private lateinit var playButton: TextView
    private lateinit var seek: SeekBar
    private lateinit var time: TextView
    private lateinit var strip: LinearLayout
    private lateinit var tabRow: LinearLayout
    private lateinit var panel: LinearLayout
    private lateinit var panelScroll: ScrollView
    private var exportDialog: Dialog? = null

    private val prefs by lazy { getSharedPreferences("ui", 0) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).roundToInt()
    private val font get() = Fonts.get(this, fontIndex)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Diag.init(applicationContext)
        Diag.log("app started, ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.SDK_INT}")
        Catalog.load(applicationContext)
        theme = Theme.ALL[prefs.getInt("theme", 0).coerceIn(0, Theme.ALL.size - 1)]
        fontIndex = prefs.getInt("font", 0).coerceIn(0, Fonts.ALL.size - 1)
        project = Project.load(this)
        player = Player(applicationContext)
        player.onPosition = { us, playing ->
            val total = project.durationUs()
            seek.progress = if (total > 0) (us * 1000 / total).toInt() else 0
            time.text = "${clock(us)} / ${clock(total)}"
            playButton.text = if (playing) "❚❚" else "▶"
            if (playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        player.onError = { toast("Не удалось показать кадр: $it") }
        build()
        player.setProject(project.snapshot())
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 9)
    }

    override fun onStart() {
        super.onStart()
        ExportState.listener = { updateExport() }
        if (ExportState.running || ExportState.message.isNotEmpty()) { showProgress(); updateExport() }
        else surface?.let { player.attach(it, surfaceW, surfaceH) }
    }

    override fun onStop() {
        super.onStop()
        ExportState.listener = null
        player.suspendPlayback()
        project.save(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        exportDialog?.dismiss()
        player.release()
        worker.shutdownNow()
    }

    private fun clock(us: Long): String {
        val s = us / 1_000_000
        return "%d:%02d".format(s / 60, s % 60)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    // ---------------------------------------------------------------- widgets

    private fun shape(fill: Int, stroke: Int = 0, radius: Int = 12) = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(radius).toFloat()
        if (stroke != 0) setStroke(dp(1), stroke)
    }

    private fun label(text: String, size: Float = 14f, color: Int = theme.text) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color); typeface = font
    }

    private fun button(text: String, active: Boolean = false, size: Float = 13f, onClick: () -> Unit) = label(text, size).apply {
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(9), dp(12), dp(9))
        minHeight = dp(40)
        val top = if (active) theme.accent else lighten(theme.panel, 14)
        val bottom = if (active) lighten(theme.accent, -40) else theme.panel
        val bg = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).apply {
            cornerRadius = dp(10).toFloat(); setStroke(dp(1), if (active) theme.accent else theme.line)
        }
        background = RippleDrawable(ColorStateList.valueOf(theme.line), bg, null)
        if (active) setTextColor(if (Color.luminance(theme.accent) > 0.45f) Color.BLACK else Color.WHITE)
        setOnClickListener { onClick() }
    }

    private fun lighten(c: Int, d: Int) = Color.rgb(
        (Color.red(c) + d).coerceIn(0, 255), (Color.green(c) + d).coerceIn(0, 255), (Color.blue(c) + d).coerceIn(0, 255))

    private fun row(vararg views: View, weight: Boolean = true) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        for (v in views) addView(v, LinearLayout.LayoutParams(if (weight) 0 else -2, -2, if (weight) 1f else 0f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
    }

    private fun grid(items: List<View>, columns: Int) {
        for (chunk in items.chunked(columns)) {
            val views = chunk.toMutableList()
            while (views.size < columns) views.add(View(this))
            panel.addView(row(*views.toTypedArray()))
        }
    }

    private fun chips(items: List<String>, current: Int, onPick: (Int) -> Unit): View {
        val views = items.mapIndexed { i, s -> button(s, i == current) { onPick(i) } }
        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(row(*views.toTypedArray(), weight = false))
            // keep the chosen section on screen after the panel is rebuilt
            post { views.getOrNull(current)?.let { scrollTo((it.left - dp(40)).coerceAtLeast(0), 0) } }
        }
    }

    private fun slider(title: String, max: Int, value: Int, format: (Int) -> String, onDone: (Int) -> Unit): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), dp(6), dp(6), 0) }
        val text = label("$title: ${format(value)}", 13f)
        val bar = SeekBar(this).apply {
            this.max = max; progress = value
            progressTintList = ColorStateList.valueOf(theme.accent); thumbTintList = ColorStateList.valueOf(theme.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) { text.text = "$title: ${format(p)}" }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) = onDone(s.progress)
            })
        }
        box.addView(text)
        box.addView(bar, LinearLayout.LayoutParams(-1, dp(34)))
        return box
    }

    // ---------------------------------------------------------------- layout

    private fun build() {
        window.statusBarColor = theme.bg
        window.navigationBarColor = theme.bg
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = BitmapDrawable(resources, theme.tile(resources.displayMetrics.density)).apply {
                setTileModeXY(android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT)
            }
            fitsSystemWindows = true
        }

        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), dp(4), dp(6), dp(4)) }
        header.addView(label("Rin-video maker", 20f, theme.accent), LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(row(button("Стиль") { pickStyle() }, button("Сохранить видео", true) { exportOptions() }, weight = false))
        root.addView(header)

        previewBox = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        texture = TextureView(this).apply { surfaceTextureListener = this@MainActivity; setOnClickListener { player.toggle() } }
        previewBox.addView(texture, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        emptyHint = label("＋\nДобавить фото и видео", 18f, theme.accent).apply {
            gravity = Gravity.CENTER; setOnClickListener { pickGallery() }
        }
        previewBox.addView(emptyHint, FrameLayout.LayoutParams(-1, -1))
        root.addView(previewBox, LinearLayout.LayoutParams(-1, (resources.displayMetrics.heightPixels * 0.31f).toInt()))
        previewBox.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, oright, ob ->
            if (r - l != oright - ol || b - t != ob - ot) fitPreview()
        }

        val transport = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(2), dp(8), dp(2)) }
        playButton = button("▶", true, 15f) { player.toggle() }
        transport.addView(playButton, LinearLayout.LayoutParams(dp(52), -2))
        seek = SeekBar(this).apply {
            max = 1000
            progressTintList = ColorStateList.valueOf(theme.accent); thumbTintList = ColorStateList.valueOf(theme.accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    if (fromUser) player.seek(project.durationUs() * p / 1000)
                }
                override fun onStartTrackingTouch(s: SeekBar) { player.pause() }
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        transport.addView(seek, LinearLayout.LayoutParams(0, dp(36), 1f))
        time = label("0:00 / 0:00", 12f, theme.dim)
        transport.addView(time)
        root.addView(transport)

        strip = LinearLayout(this).apply { setPadding(dp(6), dp(4), dp(6), dp(4)); gravity = Gravity.CENTER_VERTICAL }
        root.addView(HorizontalScrollView(this).apply { addView(strip); setBackgroundColor(Color.argb(90, 0, 0, 0)) })

        tabRow = LinearLayout(this)
        root.addView(HorizontalScrollView(this).apply { addView(tabRow); isHorizontalScrollBarEnabled = false })
        panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), dp(2), dp(6), dp(24)) }
        panelScroll = ScrollView(this).apply { addView(panel) }
        root.addView(panelScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        refresh()
    }

    private fun fitPreview() {
        val w = previewBox.width
        val h = previewBox.height
        if (w == 0 || h == 0) return
        val r = project.aspectRatio
        val nw = if (w.toFloat() / h > r) (h * r).toInt() else w
        val nh = if (w.toFloat() / h > r) h else (w / r).toInt()
        val lp = texture.layoutParams as FrameLayout.LayoutParams
        if (lp.width != nw || lp.height != nh) {
            lp.width = nw; lp.height = nh
            previewBox.post { texture.layoutParams = lp }
        }
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
        surface = Surface(st); surfaceW = w; surfaceH = h
        if (!ExportState.running) player.attach(surface!!, w, h)
    }
    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
        surfaceW = w; surfaceH = h
        if (!ExportState.running) surface?.let { player.attach(it, w, h) }
    }
    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        player.detach(); surface?.release(); surface = null
        return true
    }
    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}

    // ---------------------------------------------------------------- state

    private fun refresh() {
        selected = selected.coerceIn(0, (project.clips.size - 1).coerceAtLeast(0))
        emptyHint.visibility = if (project.clips.isEmpty()) View.VISIBLE else View.GONE
        buildStrip()
        buildPanel()
        fitPreview()
    }

    /** Call after any edit: saves, redraws the screen and updates the player. */
    private fun changed(rebuild: Boolean = true) {
        project.save(this)
        player.setProject(project.snapshot())
        if (rebuild) refresh()
    }

    private fun buildStrip() {
        strip.removeAllViews()
        for ((i, c) in project.clips.withIndex()) {
            if (i > 0) strip.addView(button(if (c.transition.isEmpty()) "│" else "⇄", c.transition.isNotEmpty(), 12f) {
                selected = i; tab = 1; refresh(); previewClip(i)
            }.apply { setPadding(0, 0, 0, 0) }, LinearLayout.LayoutParams(dp(30), dp(34)))
            val cell = FrameLayout(this).apply {
                background = shape(theme.panel, if (i == selected) theme.accent else theme.line, 8)
                setPadding(dp(3), dp(3), dp(3), dp(3))
                setOnClickListener { selected = i; refresh(); seekToClip(i) }
            }
            val img = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            cell.addView(img, FrameLayout.LayoutParams(-1, -1))
            val mark = (if (c.isVideo) "🎬 " else "") + "%.1f с".format(c.durationMs / 1000f) + (if (c.effect.isNotEmpty()) " ✦" else "")
            cell.addView(label(mark, 10f, Color.WHITE).apply { setBackgroundColor(Color.argb(150, 0, 0, 0)); setPadding(dp(3), 0, dp(3), 0) },
                FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START))
            strip.addView(cell, LinearLayout.LayoutParams(dp(72), dp(60)))
            thumbnail(c, img)
        }
        strip.addView(button("＋ Галерея", project.clips.isEmpty()) { pickGallery() }, LinearLayout.LayoutParams(-2, dp(60)).apply { leftMargin = dp(8) })
        strip.addView(button("＋ Файлы") { pickMedia() }, LinearLayout.LayoutParams(-2, dp(60)).apply { leftMargin = dp(8) })
    }

    private fun thumbnail(c: Clip, view: ImageView) {
        thumbs.get(c.uri)?.let { view.setImageBitmap(it); return }
        worker.execute {
            val b = try {
                if (c.isVideo) MediaMetadataRetriever().let { r ->
                    r.setDataSource(this, Uri.parse(c.uri))
                    val f = r.getScaledFrameAtTime(c.trimStartMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 240, 240)
                    r.release(); f
                } else decodeBitmap(this, Uri.parse(c.uri), 240)
            } catch (e: Throwable) { null } ?: return@execute
            thumbs.put(c.uri, b)
            main.post { view.setImageBitmap(b) }
        }
    }

    private fun seekToClip(i: Int) {
        val s = project.segments().getOrNull(i) ?: return
        player.pause()
        player.seek(s.startUs + s.transUs + 100_000)
    }

    /** Plays the moment where clip i begins so the transition is visible. */
    private fun previewClip(i: Int) {
        val s = project.segments().getOrNull(i) ?: return
        // only the moment of the transition (with a little before and after), not the whole video
        val from = maxOf(0L, s.startUs - 700_000)
        val to = if (s.transUs > 0) s.startUs + s.transUs + 700_000 else minOf(s.endUs, s.startUs + 3_000_000)
        player.playRange(from, minOf(to, project.durationUs()))
    }

    private fun buildPanel() {
        tabRow.removeAllViews()
        tabRow.addView(row(*TABS.mapIndexed { i, s ->
            button(s, i == tab) { tab = i; panelScroll.scrollTo(0, 0); buildPanel() }
        }.toTypedArray(), weight = false))
        panel.removeAllViews()
        val clip = project.clips.getOrNull(selected)
        if (tab < 3 && clip == null) {
            panel.addView(label("Нажмите «＋ Галерея» или «＋ Файлы», чтобы добавить фото и видео.", 14f, theme.dim).apply { setPadding(dp(8), dp(16), dp(8), 0) })
            return
        }
        when (tab) {
            0 -> clipPanel(clip!!)
            1 -> transitionPanel(clip!!)
            2 -> effectPanel(clip!!)
            3 -> musicPanel()
            4 -> textPanel(clip)
            else -> framePanel()
        }
    }

    // ---------------------------------------------------------------- panels

    private fun move(d: Int) {
        val j = selected + d
        if (j < 0 || j >= project.clips.size) return
        java.util.Collections.swap(project.clips, selected, j)
        selected = j
        changed()
    }

    private fun clipPanel(c: Clip) {
        panel.addView(label("Клип ${selected + 1} из ${project.clips.size} · ${c.width}×${c.height}" + if (c.isVideo) " · ${c.fps} кадр/с" else "", 13f, theme.dim))
        panel.addView(row(
            button("◀ Раньше") { move(-1) }, button("Позже ▶") { move(1) },
            button("Повернуть ⟳") { c.userRotation = (c.userRotation + 90) % 360; changed() },
            button("Удалить ✕") { project.clips.removeAt(selected); changed() }))
        if (c.isVideo) {
            val max = (c.sourceMs / 100).toInt().coerceAtLeast(1)
            panel.addView(slider("Начало", max, (c.trimStartMs / 100).toInt(), { "%.1f с".format(it / 10f) }) {
                c.trimStartMs = minOf(it * 100L, c.trimEndMs - 500).coerceAtLeast(0); changed()
                seekToClip(selected)
            })
            panel.addView(slider("Конец", max, (c.trimEndMs / 100).toInt(), { "%.1f с".format(it / 10f) }) {
                c.trimEndMs = maxOf(it * 100L, c.trimStartMs + 500).coerceAtMost(c.sourceMs); changed()
            })
            panel.addView(slider("Громкость видео", 150, (c.volume * 100).roundToInt(), { "$it%" }) { c.volume = it / 100f; changed(false) })
        } else {
            panel.addView(slider("Длительность фото", 190, (c.photoMs / 100).toInt() - 10, { "%.1f с".format((it + 10) / 10f) }) {
                c.photoMs = (it + 10) * 100L; changed()
            })
            panel.addView(row(
                button(if (c.motion) "Плавное движение: вкл" else "Плавное движение: выкл", c.motion) { c.motion = !c.motion; changed() },
                button("Это время всем фото") {
                    project.clips.filter { !it.isVideo }.forEach { it.photoMs = c.photoMs; it.motion = c.motion }; changed()
                }))
        }
    }

    private fun transitionPanel(c: Clip) {
        if (project.clips.size < 2) {
            panel.addView(label("Переходы появляются между клипами. Добавьте ещё хотя бы один файл.", 14f, theme.dim))
            return
        }
        if (selected == 0) selected = 1
        val clip = project.clips[selected]
        val cats = Catalog.transitions.map { it.category }.distinct()
        val list = Catalog.transitions.filter { it.category == cats[trCategory] }
        panel.addView(label("Переход между клипами $selected и ${selected + 1}", 13f, theme.dim))
        panel.addView(chips(cats.map { n -> "$n (${Catalog.transitions.count { it.category == n }})" }, trCategory) { trCategory = it; buildPanel() })
        panel.addView(row(
            button("Без перехода", clip.transition.isEmpty()) { clip.transition = ""; changed() },
            button("Этот всем") {
                project.clips.drop(1).forEach { it.transition = clip.transition; it.transitionMs = clip.transitionMs }
                changed(); toast("Применено ко всем клипам")
            },
            button("Разные всем") {
                var pool = list.shuffled()
                project.clips.drop(1).forEachIndexed { i, x -> x.transition = pool[i % pool.size].id }
                changed(); toast("Случайные переходы из раздела «${cats[trCategory]}»")
            }))
        panel.addView(slider("Длительность перехода", 27, (clip.transitionMs / 100).toInt() - 3, { "%.1f с".format((it + 3) / 10f) }) {
            clip.transitionMs = (it + 3) * 100L; changed()
        })
        grid(list.map { d ->
            button(d.name, clip.transition == d.id, 12f) {
                clip.transition = d.id
                val y = panelScroll.scrollY
                changed()
                panelScroll.post { panelScroll.scrollTo(0, y) }
                previewClip(selected)
            }
        }, 2)
    }

    private fun effectPanel(c: Clip) {
        val cats = Catalog.effects.map { it.category }.distinct()
        val list = Catalog.effects.filter { it.category == cats[fxCategory] }
        panel.addView(label("Эффект клипа ${selected + 1} · всего эффектов: ${Catalog.effects.size}", 13f, theme.dim))
        panel.addView(chips(cats, fxCategory) { fxCategory = it; buildPanel() })
        panel.addView(row(
            button("Без эффекта", c.effect.isEmpty()) { c.effect = ""; changed() },
            button("Этот всем") {
                project.clips.forEach { it.effect = c.effect; it.strength = c.strength }
                changed(); toast("Применено ко всем клипам")
            }))
        panel.addView(slider("Сила эффекта", 100, (c.strength * 100).roundToInt(), { "$it%" }) { c.strength = it / 100f; changed(false) })
        grid(list.map { d ->
            button(d.name, c.effect == d.id, 12f) {
                c.effect = d.id
                val y = panelScroll.scrollY
                changed()
                panelScroll.post { panelScroll.scrollTo(0, y) }
                project.segments().getOrNull(selected)?.let { s ->
                    // only this clip, at most a few seconds of it
                    val from = s.startUs + s.transUs
                    player.playRange(from, minOf(s.endUs, from + 4_000_000))
                }
            }
        }, 2)
    }

    private fun musicPanel() {
        panel.addView(row(button("＋ Добавить свою музыку", true) { pickMusic() }))
        if (project.music.isEmpty())
            panel.addView(label("Музыка не выбрана. Несколько песен будут играть по очереди; если видео длиннее, список повторится.", 13f, theme.dim))
        for ((i, t) in project.music.withIndex()) {
            val line = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            line.addView(label("♪ ${t.name}  ${clock(t.durationMs * 1000)}", 13f).apply { maxLines = 1 }, LinearLayout.LayoutParams(0, -2, 1f))
            line.addView(row(button("▲") {
                if (i > 0) { java.util.Collections.swap(project.music, i, i - 1); changed() }
            }, button("✕") { project.music.removeAt(i); changed() }, weight = false))
            panel.addView(line)
        }
        panel.addView(slider("Громкость музыки", 150, (project.musicVolume * 100).roundToInt(), { "$it%" }) { project.musicVolume = it / 100f; changed(false) })
        if (project.clips.any { it.isVideo }) {
            val v = project.clips.first { it.isVideo }.volume
            panel.addView(slider("Звук всех видео", 150, (v * 100).roundToInt(), { "$it%" }) { p ->
                project.clips.forEach { it.volume = p / 100f }; changed(false)
            })
        }
    }

    private fun input(hint: String, value: String, onDone: (String) -> Unit) = EditText(this).apply {
        setText(value); this.hint = hint; setTextColor(theme.text); setHintTextColor(theme.dim); typeface = font; textSize = 15f
        background = shape(theme.panel, theme.line); setPadding(dp(12), dp(10), dp(12), dp(10))
        addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable) = onDone(s.toString())
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
    }

    private fun textPanel(c: Clip?) {
        panel.addView(label("Заголовок (первые 4 секунды)", 13f, theme.dim))
        panel.addView(input("Например: Наше лето", project.title) { project.title = it; changed(false) })
        panel.addView(row(*listOf("Сверху", "По центру", "Снизу").mapIndexed { i, s ->
            button(s, project.titlePos == i) { project.titlePos = i; changed() }
        }.toTypedArray()))
        if (c != null) {
            panel.addView(label("Подпись клипа ${selected + 1} (внизу кадра)", 13f, theme.dim))
            panel.addView(input("Подпись", c.caption) { c.caption = it; changed(false) })
        }
        val colors = listOf(-1, 0xFFFFD166.toInt(), 0xFFFF6B6B.toInt(), 0xFF7BD8FF.toInt(), 0xFFA8E66C.toInt(), 0xFFFF9AD5.toInt())
        panel.addView(row(*colors.map { col ->
            View(this).apply {
                background = shape(col, if (project.titleColor == col) theme.accent else theme.line, 20)
                minimumHeight = dp(34)
                setOnClickListener { project.titleColor = col; changed() }
            }
        }.toTypedArray()))
        panel.addView(label("Шрифт надписей в видео", 13f, theme.dim))
        grid(Fonts.ALL.mapIndexed { i, f ->
            button(f.second, project.font == i, 14f) {
                val y = panelScroll.scrollY
                project.font = i; changed()
                panelScroll.post { panelScroll.scrollTo(0, y) }
            }.apply { typeface = Fonts.get(this@MainActivity, i) }
        }, 2)
    }

    private fun framePanel() {
        panel.addView(label("Формат кадра", 13f, theme.dim))
        panel.addView(row(*listOf("16:9", "9:16", "1:1", "4:5").mapIndexed { i, s ->
            button(s, project.aspect == i) { project.aspect = i; changed() }
        }.toTypedArray()))
        panel.addView(label("Если фото или видео другой формы", 13f, theme.dim))
        panel.addView(row(*listOf("Размытый фон", "Чёрные поля", "Заполнить").mapIndexed { i, s ->
            button(s, project.fit == i) { project.fit = i; changed() }
        }.toTypedArray()))
        panel.addView(row(button("Очистить проект") {
            AlertDialog.Builder(this).setTitle("Убрать все файлы, музыку и надписи?")
                .setPositiveButton("Очистить") { _, _ ->
                    player.pause(); project.clips.clear(); project.music.clear(); project.title = ""; selected = 0; changed()
                }.setNegativeButton("Отмена", null).show()
        }))
    }

    // ---------------------------------------------------------------- dialogs

    private fun dialog(title: String, body: View): Dialog {
        val d = Dialog(this)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(14))
            background = shape(theme.bg, theme.accent, 18)
        }
        box.addView(label(title, 18f, theme.accent).apply { setPadding(dp(4), 0, 0, dp(8)) })
        box.addView(ScrollView(this).apply { addView(body) })
        d.setContentView(box)
        d.window!!.setBackgroundDrawableResource(android.R.color.transparent)
        d.window!!.setLayout((resources.displayMetrics.widthPixels * 0.94f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        return d
    }

    private fun pickStyle() {
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lateinit var d: Dialog
        fun apply() {
            d.dismiss(); project.save(this)
            player.detach()
            build()
        }
        body.addView(row(button("Диагностика и журнал") { d.dismiss(); diagnostics() }))
        body.addView(label("Тема оформления (${Theme.ALL.size})", 13f, theme.dim).apply { setPadding(0, dp(8), 0, 0) })
        for (chunk in Theme.ALL.withIndex().chunked(2)) {
            body.addView(row(*chunk.map { (i, t) ->
                label((if (t === theme) "✓ " else "") + t.name, 13f, t.text).apply {
                    gravity = Gravity.CENTER; minHeight = dp(52)
                    background = BitmapDrawable(resources, t.tile(1f)).let { tile ->
                        tile.setTileModeXY(android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT)
                        android.graphics.drawable.LayerDrawable(arrayOf(tile, shape(0, t.accent, 8)))
                    }
                    setOnClickListener { prefs.edit().putInt("theme", i).apply(); theme = t; apply() }
                }
            }.toTypedArray()))
        }
        body.addView(label("Шрифт приложения (${Fonts.ALL.size})", 13f, theme.dim).apply { setPadding(0, dp(12), 0, 0) })
        for (chunk in Fonts.ALL.withIndex().chunked(2)) {
            body.addView(row(*chunk.map { (i, f) ->
                button(f.second, i == fontIndex, 15f) { prefs.edit().putInt("font", i).apply(); fontIndex = i; apply() }
                    .apply { typeface = Fonts.get(this@MainActivity, i) }
            }.toTypedArray()))
        }
        d = dialog("Стиль приложения", body)
        d.show()
    }

    private fun exportOptions() {
        if (project.clips.isEmpty()) { toast("Сначала добавьте фото или видео"); return }
        player.pause()
        var side = prefs.getInt("side", 1080)
        var fps = prefs.getInt("fps", 30)
        var hevc = prefs.getBoolean("hevc", false)
        var maxQ = prefs.getBoolean("maxq", true)
        var tv = prefs.getBoolean("tv", true)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lateinit var d: Dialog
        fun fill() {
            body.removeAllViews()
            fun choice(title: String, names: List<String>, current: Int, onPick: (Int) -> Unit) {
                body.addView(label(title, 13f, theme.dim).apply { setPadding(0, dp(8), 0, 0) })
                for (chunk in names.withIndex().chunked(3)) {
                    val views = chunk.map { (i, s) -> button(s, i == current) { onPick(i); fill() } as View }.toMutableList()
                    while (views.size < 3) views.add(View(this))
                    body.addView(row(*views.toTypedArray()))
                }
            }
            val sides = listOf(0, 2160, 1440, 1080, 720, 480)
            choice("Разрешение", listOf("Как исходник", "4K", "2K", "Full HD", "HD 720p", "480p"), sides.indexOf(side)) { side = sides[it] }
            val rates = listOf(60, 50, 30, 25, 24, 15)
            choice("Кадров в секунду", rates.map { "$it" }, rates.indexOf(fps)) { fps = rates[it] }
            choice("Формат файла", listOf("MP4 H.264", "MP4 H.265"), if (hevc) 1 else 0) { hevc = it == 1 }
            choice("Качество", listOf("Максимум", "Экономно"), if (maxQ) 0 else 1) { maxQ = it == 0 }
            choice("Совместимость", listOf("Для ТВ и плееров", "Максимум деталей"), if (tv) 0 else 1) { tv = it == 0 }
            if (tv) body.addView(label("Для ТВ: H.264, не больше Full HD и 30 кадров/с, умеренный битрейт: такой файл открывается почти на любом телевизоре. Для 4K, H.265 и 60 кадров выберите «Максимум деталей».", 12f, theme.dim).apply { setPadding(0, dp(6), 0, 0) })
            val set = ExportSettings(side, fps, hevc, maxQ, tv)
            val (w, h) = ExportMath.size(project, side)
            val mb = (ExportMath.bitrate(w, h, fps, set) + 320_000.0) / 8 * project.durationUs() / 1e6 / 1e6
            body.addView(label("Кадр $w×$h · длительность ${clock(project.durationUs())} · около ${mb.roundToInt()} МБ\nЗвук: AAC 320 кбит/с", 13f).apply { setPadding(0, dp(10), 0, dp(6)) })
            body.addView(row(button("Отмена") { d.dismiss() }, button("Создать видео", true) {
                prefs.edit().putInt("side", side).putInt("fps", fps).putBoolean("hevc", hevc).putBoolean("maxq", maxQ).putBoolean("tv", tv).apply()
                d.dismiss()
                startExport(set)
            }))
        }
        d = dialog("Сохранить видео", body)
        fill()
        d.show()
    }

    private fun startExport(set: ExportSettings) {
        player.suspendPlayback()
        ExportState.project = project.snapshot()
        ExportState.settings = set
        ExportState.running = true
        ExportState.progress = 0f
        ExportState.frame = null
        ExportState.result = null
        ExportState.message = ""
        showProgress()
        startForegroundService(Intent(this, ExportService::class.java))
    }

    private var progressBar: ProgressBar? = null
    private var progressImage: ImageView? = null
    private var progressText: TextView? = null
    private var progressButtons: LinearLayout? = null
    private var buttonsForDone: Boolean? = null

    private fun showProgress() {
        exportDialog?.dismiss()
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        progressImage = ImageView(this).apply { adjustViewBounds = true; setBackgroundColor(Color.BLACK) }
        body.addView(progressImage, LinearLayout.LayoutParams(-1, dp(220)))
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000; progressTintList = ColorStateList.valueOf(theme.accent)
        }
        body.addView(progressBar, LinearLayout.LayoutParams(-1, dp(24)).apply { topMargin = dp(8) })
        progressText = label("", 14f)
        body.addView(progressText)
        progressButtons = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(progressButtons)
        buttonsForDone = null
        exportDialog = dialog("Создание видео", body).apply {
            setCancelable(false)
            window!!.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            show()
        }
    }

    private fun closeProgress() {
        exportDialog?.dismiss()
        exportDialog = null
        ExportState.message = ""
        ExportState.frame = null
        surface?.let { player.attach(it, surfaceW, surfaceH) }
    }

    private fun updateExport() {
        val s = ExportState
        if (exportDialog == null) return
        progressImage?.setImageBitmap(s.frame)
        progressBar?.progress = (s.progress * 1000).toInt()
        progressText?.text = if (s.running) "Готово ${(s.progress * 100).toInt()}%. Плеер показывает, что сейчас записывается." else s.message
        val done = !s.running
        if (buttonsForDone == done) return
        buttonsForDone = done
        val box = progressButtons!!
        box.removeAllViews()
        if (!done) box.addView(row(button("Отменить") { s.exporter?.cancelled = true }))
        else {
            val uri = s.result
            if (uri != null) box.addView(row(button("Диагностика") { diagnostics(uri) }))
            if (uri != null) box.addView(row(
                button("▶ Смотреть", true) { open(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/mp4")) },
                button("Поделиться") {
                    open(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("video/mp4").putExtra(Intent.EXTRA_STREAM, uri), "Поделиться"))
                }))
            box.addView(row(button("Закрыть") { closeProgress() }))
        }
    }

    /** Phone info, codecs, the last saved video and the journal: to look at, copy or send. */
    private fun diagnostics(last: Uri? = ExportState.result) {
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lateinit var d: Dialog
        val text = label("Собираю данные…", 11f, theme.dim).apply { setTextIsSelectable(true) }
        var report = ""
        fun refresh(file: Uri?) {
            text.text = "Собираю данные…"
            worker.execute {
                report = Diag.report(this, file)
                main.post { text.text = report.takeLast(6000) }
            }
        }
        body.addView(label("Если видео не открывается на ТВ или что-то не работает: нажмите «Проверить файл», выберите сохранённое видео, затем «Отправить журнал» и пришлите мне.", 12f, theme.dim))
        body.addView(row(button("Проверить файл") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*"), CHECK_FILE)
            d.dismiss()
        }, button("Обновить") { refresh(last) }))
        body.addView(row(button("Копировать", true) {
            (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                .setPrimaryClip(android.content.ClipData.newPlainText("Rin-video maker log", report))
            toast("Журнал скопирован, вставьте его в сообщение")
        }, button("Отправить журнал", true) {
            val u = try { Diag.saveToDownloads(this, report) } catch (e: Exception) { null }
            val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Rin-video maker: журнал")
            if (u != null) i.putExtra(Intent.EXTRA_STREAM, u) else i.putExtra(Intent.EXTRA_TEXT, report.takeLast(60_000))
            open(Intent.createChooser(i, "Отправить журнал"))
            if (u != null) toast("Файл сохранён: Загрузки/Rin-video-maker-log.txt")
        }))
        body.addView(row(button("Очистить журнал") { Diag.clear(); refresh(last) }, button("Закрыть") { d.dismiss() }))
        body.addView(ScrollView(this).apply { addView(text) }, LinearLayout.LayoutParams(-1, dp(300)).apply { topMargin = dp(8) })
        d = dialog("Диагностика", body)
        d.show()
        refresh(last)
    }

    private fun open(i: Intent) {
        try { startActivity(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
        catch (e: ActivityNotFoundException) { toast("Не найдено приложение для этого действия") }
    }

    // ---------------------------------------------------------------- import

    private fun pickMedia() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        startActivityForResult(i, PICK_MEDIA)
    }

    /** The phone's gallery: the system photo picker on Android 13+, the gallery app chooser before that. */
    private fun pickGallery() {
        val i = if (Build.VERSION.SDK_INT >= 33)
            Intent(MediaStore.ACTION_PICK_IMAGES).putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, MediaStore.getPickImagesMaxLimit())
        else
            Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        try { startActivityForResult(i, PICK_MEDIA) }
        catch (e: ActivityNotFoundException) { pickMedia() }
    }

    private fun pickMusic() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*")
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        startActivityForResult(i, PICK_MUSIC)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode != RESULT_OK || data == null) return
        if (requestCode == CHECK_FILE) { data.data?.let { diagnostics(it) }; return }
        val uris = ArrayList<Uri>()
        data.clipData?.let { c -> for (i in 0 until c.itemCount) uris.add(c.getItemAt(i).uri) } ?: data.data?.let { uris.add(it) }
        uris.forEach {
            try { contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: SecurityException) { }
        }
        toast("Добавляю файлы: ${uris.size}")
        worker.execute {
            if (requestCode == PICK_MEDIA) {
                val clips = uris.mapNotNull { Importer.clip(this, it) }
                clips.forEach { Diag.log("imported ${if (it.isVideo) "video" else "photo"} ${it.width}x${it.height} ${it.durationMs} ms") }
                main.post {
                    var id = (project.clips.maxOfOrNull { it.id } ?: 0L)
                    clips.forEach {
                        it.id = ++id
                        if (project.clips.isNotEmpty()) it.transition = "Простые|Плавное растворение"
                        project.clips.add(it)
                    }
                    if (clips.size < uris.size) toast("Не удалось открыть файлов: ${uris.size - clips.size}")
                    changed()
                }
            } else {
                val tracks = uris.mapNotNull { Importer.track(this, it) }
                main.post {
                    project.music.addAll(tracks)
                    if (tracks.size < uris.size) toast("Не удалось открыть файлов: ${uris.size - tracks.size}")
                    tab = 3
                    changed()
                }
            }
        }
    }
}
