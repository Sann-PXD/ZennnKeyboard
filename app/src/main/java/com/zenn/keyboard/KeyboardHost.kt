package com.zenn.keyboard

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import kotlin.math.hypot
import kotlin.math.min

private const val HOST_PREFS = "layout"

// Kunci pengaturan. Portrait dan landscape punya pengaturan sendiri-sendiri:
// awalan "p_" untuk portrait dan "l_" untuk landscape.
private const val HOST_KEY_HEIGHT = "key_height_dp"
private const val HOST_KEY_FLOAT_HEIGHT = "float_key_dp"
private const val HOST_KEY_FLOAT_WIDTH = "float_width_dp"
private const val HOST_KEY_FLOATING = "floating"
private const val HOST_KEY_X = "float_x"
private const val HOST_KEY_Y = "float_y"
private const val HOST_KEY_SPLIT = "split"
private const val HOST_UNSET = Int.MIN_VALUE

// Tinggi tombol (dp). Tidak ada batas atas selain layar; batas bawah hanya agar tombol masih bisa ditekan.
// Nilai awal (belum pernah diubah) dibatasi supaya tidak menutupi layar kecil/landscape.
private const val HOST_DEFAULT_KEY_DP = 48
private const val HOST_FLOAT_DEFAULT_KEY_DP = 34
private const val HOST_MIN_KEY_DP = 8
private const val HOST_DEFAULT_SCREEN_FRACTION = 0.55f

// Lebar keyboard melayang (dp)
private const val HOST_FLOAT_MIN_WIDTH_DP = 120
private const val HOST_FLOAT_DEFAULT_MAX_WIDTH_DP = 380
private const val HOST_FLOAT_DEFAULT_WIDTH_FRACTION = 0.8f

// Susunan di dalam keyboard: [bilah ubah ukuran, baris atas, area isi, pegangan ukuran (melayang)]
private const val HOST_BAR_INDEX = 1
private const val HOST_BODY_INDEX = 2
private const val HOST_TOOLBAR_DP = 44
private const val HOST_FOOTER_DP = 24
private const val HOST_PILL_WIDTH_DP = 40
private const val HOST_PILL_HEIGHT_DP = 4

// Tinggi bagian selain deretan tombol: baris atas + padding (tanpa bilah ubah ukuran)
private const val HOST_CHROME_DP = 58
private const val HOST_BAR_ROW_DP = 46

// Ukuran teks tombol dan tinggi chip baris atas ikut skala tinggi tombol
private const val HOST_TEXT_RATIO = 0.44f
private const val HOST_TEXT_MIN_SP = 9f
private const val HOST_TEXT_MAX_SP = 24f
private const val HOST_LONG_LABEL_SCALE = 0.75f
private const val HOST_BAR_RATIO = 0.9f
private const val HOST_BAR_MIN_DP = 34
private const val HOST_BAR_MAX_DP = 44

private const val HOST_CORNER_DP = 18
private const val HOST_FLOAT_MARGIN_DP = 48
private const val HOST_FLOAT_ELEVATION_DP = 8
private const val HOST_PLACEHOLDER_DP = 1
private const val HOST_PLACE_RETRY_MS = 30L
private const val HOST_PLACE_MAX_RETRY = 10

// Mengatur tempat dan ukuran keyboard: menempel di bawah atau melayang, tinggi tombol,
// susunan huruf terpisah (landscape), dan latar kaca. Semua pengaturan dipisah per orientasi.
// Pengubah ukuran tidak tampil terus: dibuka dari menu ☰ > "Ubah ukuran", ditutup dengan "Selesai".
// Saat mengubah ukuran: geser bilah atas = ubah tinggi (menempel) / pindah (melayang);
// pegangan bawah (hanya melayang) = ubah lebar dan tinggi.
class KeyboardHost(
    private val service: InputMethodService,
    private val ui: KeyboardUi,
) : LayoutControls {
    // Dipakai sebagai input view milik sistem
    val view = FrameLayout(service)

    private val prefs = service.getSharedPreferences(HOST_PREFS, Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(service).scaledTouchSlop
    private val metrics get() = service.resources.displayMetrics
    private val landscape =
        service.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    private val prefix = if (landscape) "l_" else "p_"
    private val pill = View(service)
    private val hint = TextView(service)
    private val toolbar = LinearLayout(service)
    private val footer = LinearLayout(service)
    private val origin = IntArray(2)
    private var popup: PopupWindow? = null

    private var floating = prefs.getBoolean(prefKey(HOST_KEY_FLOATING), false)
    private var dockKeyDp = prefs.getInt(prefKey(HOST_KEY_HEIGHT), HOST_UNSET)
    private var floatKeyDp = prefs.getInt(prefKey(HOST_KEY_FLOAT_HEIGHT), HOST_UNSET)
    private var floatWidthDp = prefs.getInt(prefKey(HOST_KEY_FLOAT_WIDTH), HOST_UNSET)
    private var floatX = prefs.getInt(prefKey(HOST_KEY_X), HOST_UNSET)
    private var floatY = prefs.getInt(prefKey(HOST_KEY_Y), HOST_UNSET)
    private var split = landscape && prefs.getBoolean(prefKey(HOST_KEY_SPLIT), false)
    private var resizing = false

    // Ukuran yang dipakai sekarang; belum pernah diubah = nilai awal yang menyesuaikan layar
    private val activeKeyDp: Int
        get() {
            val saved = if (floating) floatKeyDp else dockKeyDp
            return if (saved == HOST_UNSET) defaultKeyDp() else saved
        }

    // Keadaan gestur
    private var downX = 0f
    private var downY = 0f
    private var startKeyDp = 0
    private var startWidthPx = 0
    private var startX = 0
    private var startY = 0
    private var dragging = false

    override val isLandscape: Boolean get() = landscape
    override val isFloating: Boolean get() = floating
    override val isSplit: Boolean get() = split

    init {
        ui.root.layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        ui.root.setPadding(service.dp(3), 0, service.dp(3), service.dp(6))
        ui.root.addView(buildToolbar(), 0)
        ui.root.addView(buildFooter())
        ui.setSplit(split)
        applyMetrics()
        if (floating) showPlaceholder() else dock()
        refreshState()
    }

    private fun prefKey(name: String): String = prefix + name

    // Dipanggil saat jendela keyboard tampil; mode melayang baru dibuat di sini
    fun onShown() {
        if (!floating || popup != null) return
        if (view.windowToken == null) {
            view.post { onShown() }
            return
        }
        showFloating()
    }

    fun onHidden() = dismissPopup()

    fun destroy() {
        handler.removeCallbacksAndMessages(null)
        dismissPopup()
    }

    private fun dock() {
        dismissPopup()
        detachRoot()
        view.removeAllViews()
        view.addView(ui.root)
    }

    // Saat melayang, jendela keyboard bawaan hanya menyisakan 1dp supaya aplikasi tidak terdorong
    private fun showPlaceholder() {
        detachRoot()
        view.removeAllViews()
        view.addView(View(service), FrameLayout.LayoutParams(MATCH_PARENT, service.dp(HOST_PLACEHOLDER_DP)))
    }

    private fun showFloating() {
        dismissPopup()
        showPlaceholder()
        val created = PopupWindow(ui.root, floatWidthPx(), WRAP_CONTENT).apply {
            inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
            elevation = service.dp(HOST_FLOAT_ELEVATION_DP).toFloat()
        }
        try {
            created.showAtLocation(view, Gravity.TOP or Gravity.START, 0, 0)
        } catch (e: RuntimeException) {
            // Jendela melayang gagal dibuat: kembali menempel (pilihan tersimpan tidak diubah)
            floating = false
            applyMetrics()
            dock()
            refreshState()
            return
        }
        popup = created
        placeAfterShown(0)
    }

    // Posisi layar saat offset popup (0,0) dibaca dulu (origin), supaya perhitungan
    // benar baik koordinat popup relatif ke jendela keyboard maupun ke layar
    private fun placeAfterShown(attempt: Int) {
        if (popup == null) return
        val root = ui.root
        if (!root.isAttachedToWindow || !root.isLaidOut || root.width == 0) {
            if (attempt < HOST_PLACE_MAX_RETRY) {
                handler.postDelayed({ placeAfterShown(attempt + 1) }, HOST_PLACE_RETRY_MS)
            }
            return
        }
        root.getLocationOnScreen(origin)
        val x = if (floatX == HOST_UNSET) (metrics.widthPixels - root.width) / 2 else floatX
        val y = if (floatY == HOST_UNSET) {
            metrics.heightPixels - root.height - service.dp(HOST_FLOAT_MARGIN_DP)
        } else {
            floatY
        }
        moveTo(x, y)
    }

    private fun moveTo(x: Int, y: Int) {
        val maxX = (metrics.widthPixels - ui.root.width).coerceAtLeast(0)
        val maxY = (metrics.heightPixels - ui.root.height).coerceAtLeast(0)
        floatX = x.coerceIn(0, maxX)
        floatY = y.coerceIn(0, maxY)
        popup?.update(floatX - origin[0], floatY - origin[1], -1, -1)
    }

    override fun toggleFloating() {
        floating = !floating
        applyMetrics()
        if (floating) showFloating() else dock()
        refreshState()
        save()
        ui.refreshSettings()
    }

    // Hanya berlaku di landscape; susunan terpisah bagian dari pengaturan landscape
    override fun toggleSplit() {
        if (!landscape) return
        split = !split
        ui.setSplit(split)
        applyMetrics()
        save()
        ui.refreshSettings()
    }

    // Menutup menu dan menampilkan pengubah ukuran langsung di keyboard
    override fun startResize() {
        ui.closePanels()
        resizing = true
        refreshState()
        applyMetrics()
        repositionFloating()
    }

    private fun stopResize() {
        resizing = false
        refreshState()
        applyMetrics()
        save()
        repositionFloating()
    }

    // Kembali ke ukuran awal untuk mode (menempel/melayang) dan orientasi yang sedang dipakai
    private fun resetSize() {
        if (floating) {
            floatKeyDp = HOST_UNSET
            floatWidthDp = HOST_UNSET
            floatX = HOST_UNSET
            floatY = HOST_UNSET
        } else {
            dockKeyDp = HOST_UNSET
        }
        applyMetrics()
        if (floating) showFloating()
        save()
    }

    // Setelah tinggi berubah, pastikan keyboard melayang tetap di dalam layar
    private fun repositionFloating() {
        if (floating && popup != null) ui.root.post { moveTo(floatX, floatY) }
    }

    private fun dismissPopup() {
        popup?.dismiss()
        popup = null
    }

    private fun detachRoot() {
        (ui.root.parent as? ViewGroup)?.removeView(ui.root)
    }

    private fun floatWidthPx(): Int {
        val screenDp = metrics.widthPixels / metrics.density
        val defaultDp = min(screenDp * HOST_FLOAT_DEFAULT_WIDTH_FRACTION, HOST_FLOAT_DEFAULT_MAX_WIDTH_DP.toFloat())
        val widthDp = if (floatWidthDp == HOST_UNSET) defaultDp else floatWidthDp.toFloat()
        return service.dp(widthDp.coerceAtLeast(HOST_FLOAT_MIN_WIDTH_DP.toFloat()).coerceAtMost(screenDp).toInt())
    }

    // Baris kedua di atas keyboard hanya tampil di kolom email (saran email)
    private fun emailRowShown(): Boolean {
        val bar = ui.root.getChildAt(HOST_BAR_INDEX) as? ViewGroup ?: return false
        return bar.getChildAt(1)?.visibility == View.VISIBLE
    }

    fun refreshMetrics() = applyMetrics()

    // Tinggi tombol awal yang masih muat nyaman di layar ini (tidak lebih dari ukuran standar)
    private fun defaultKeyDp(): Int {
        val base = if (floating) HOST_FLOAT_DEFAULT_KEY_DP else HOST_DEFAULT_KEY_DP
        val screenDp = metrics.heightPixels / metrics.density
        val fit = ((screenDp * HOST_DEFAULT_SCREEN_FRACTION - HOST_CHROME_DP) / KEY_ROWS - 2 * KEY_GAP_DP).toInt()
        return min(base, fit).coerceAtLeast(HOST_MIN_KEY_DP)
    }

    // Tinggi tombol terbesar yang masih muat di layar; satu-satunya batas atas
    private fun maxKeyPx(): Int {
        var chromeDp = HOST_CHROME_DP
        if (emailRowShown()) chromeDp += HOST_BAR_ROW_DP
        if (resizing) chromeDp += HOST_TOOLBAR_DP
        if (floating && resizing) chromeDp += HOST_FOOTER_DP
        return (metrics.heightPixels - service.dp(chromeDp)) / KEY_ROWS - 2 * service.dp(KEY_GAP_DP)
    }

    private fun maxKeyDp(): Int = (maxKeyPx() / metrics.density).toInt().coerceAtLeast(HOST_MIN_KEY_DP)

    private fun fitKeyHeightPx(): Int =
        service.dp(activeKeyDp).coerceAtMost(maxKeyPx()).coerceAtLeast(service.dp(HOST_MIN_KEY_DP))

    // Menyamakan ukuran semua bagian dengan tinggi tombol: tombol, teks tombol, chip
    // baris atas, dan tinggi panel. Bergantung pada susunan KeyboardUi (lihat konstanta
    // HOST_*_INDEX); kalau susunannya berubah, fungsi ini ikut disesuaikan.
    private fun applyMetrics() {
        val keyPx = fitKeyHeightPx()
        val textSp = (keyPx / metrics.density * HOST_TEXT_RATIO).coerceIn(HOST_TEXT_MIN_SP, HOST_TEXT_MAX_SP)
        val barPx = (keyPx * HOST_BAR_RATIO).toInt()
            .coerceIn(service.dp(HOST_BAR_MIN_DP), service.dp(HOST_BAR_MAX_DP))
        val panelPx = KEY_ROWS * (keyPx + 2 * service.dp(KEY_GAP_DP))

        (ui.root.getChildAt(HOST_BAR_INDEX) as? ViewGroup)?.let { bar ->
            for (r in 0 until bar.childCount) {
                val row = bar.getChildAt(r) as? ViewGroup ?: continue
                for (c in 0 until row.childCount) setHeight(row.getChildAt(c), barPx)
            }
        }

        val body = ui.root.getChildAt(HOST_BODY_INDEX) as? ViewGroup ?: return
        (body.getChildAt(0) as? ViewGroup)?.let { typing ->
            for (r in 0 until typing.childCount) {
                val row = typing.getChildAt(r) as? ViewGroup ?: continue
                for (k in 0 until row.childCount) {
                    val key = row.getChildAt(k)
                    // Pengisi dan celah tengah bertinggi 0 dan dilewati
                    if ((key.layoutParams?.height ?: 0) <= 0) continue
                    setHeight(key, keyPx)
                    if (key is TextView) {
                        val scale = if (key.text.length > 2) HOST_LONG_LABEL_SCALE else 1f
                        key.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp * scale)
                    }
                }
            }
        }
        for (i in 1 until body.childCount) setHeight(body.getChildAt(i), panelPx)
    }

    private fun setHeight(target: View, px: Int) {
        val params = target.layoutParams ?: return
        if (params.height == px) return
        params.height = px
        target.layoutParams = params
    }

    private fun resizeDocked(dy: Float) {
        // Tarik ke atas = lebih tinggi; tepi atas keyboard mengikuti jari
        val deltaDp = (-dy / KEY_ROWS) / metrics.density
        dockKeyDp = (startKeyDp + deltaDp).toInt().coerceIn(HOST_MIN_KEY_DP, maxKeyDp())
        applyMetrics()
    }

    private fun resizeFloating(dx: Float, dy: Float) {
        val widthPx = (startWidthPx + dx).toInt()
            .coerceAtLeast(service.dp(HOST_FLOAT_MIN_WIDTH_DP))
            .coerceAtMost(metrics.widthPixels)
        floatWidthDp = (widthPx / metrics.density).toInt()
        val deltaDp = (dy / KEY_ROWS) / metrics.density
        floatKeyDp = (startKeyDp + deltaDp).toInt().coerceIn(HOST_MIN_KEY_DP, maxKeyDp())
        applyMetrics()
        popup?.update(floatX - origin[0], floatY - origin[1], floatWidthPx(), -1)
        // Setelah ukuran berubah, pastikan keyboard tetap di dalam layar
        ui.root.post { moveTo(floatX, floatY) }
    }

    private fun save() {
        prefs.edit()
            .putInt(prefKey(HOST_KEY_HEIGHT), dockKeyDp)
            .putInt(prefKey(HOST_KEY_FLOAT_HEIGHT), floatKeyDp)
            .putInt(prefKey(HOST_KEY_FLOAT_WIDTH), floatWidthDp)
            .putBoolean(prefKey(HOST_KEY_FLOATING), floating)
            .putInt(prefKey(HOST_KEY_X), floatX)
            .putInt(prefKey(HOST_KEY_Y), floatY)
            .putBoolean(prefKey(HOST_KEY_SPLIT), split)
            .apply()
    }

    // Latar kaca: gradasi gelap transparan + garis tepi tipis; sudut membulat penuh saat melayang
    private fun applyGlass() {
        val radius = service.dp(HOST_CORNER_DP).toFloat()
        val radii = if (floating) {
            FloatArray(8) { radius }
        } else {
            floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f)
        }
        ui.root.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Palette.glassTop, Palette.glassBottom),
        ).apply {
            cornerRadii = radii
            setStroke(1, Palette.stroke)
        }
    }

    private fun refreshState() {
        val color = if (floating) Palette.accent else Palette.textDim
        pill.background = service.roundedBackground(color, color, 2)
        hint.text = if (floating) "Seret untuk memindah" else "Seret ke atas/bawah"
        toolbar.visibility = if (resizing) View.VISIBLE else View.GONE
        footer.visibility = if (floating && resizing) View.VISIBLE else View.GONE
        applyGlass()
    }

    // Bilah ubah ukuran: Reset | area seret | Selesai. Hanya tampil setelah "Ubah ukuran" ditekan.
    @SuppressLint("ClickableViewAccessibility")
    private fun buildToolbar(): View = toolbar.apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        visibility = View.GONE
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, service.dp(HOST_TOOLBAR_DP))

        val reset = service.buildChip("Reset", "Kembalikan ukuran awal") { resetSize() }
        val done = service.buildChip("Selesai", "Selesai mengubah ukuran", KeyStyle.ACCENT) { stopResize() }

        val handle = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            contentDescription = "Area seret untuk mengubah ukuran atau memindah keyboard"
            hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            hint.setTextColor(Palette.textDim)
            hint.gravity = Gravity.CENTER
            addView(hint, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            addView(
                pill,
                LinearLayout.LayoutParams(service.dp(HOST_PILL_WIDTH_DP), service.dp(HOST_PILL_HEIGHT_DP)).apply {
                    topMargin = service.dp(4)
                },
            )
            setOnTouchListener { _, event -> onGripTouch(event) }
        }

        val chipHeight = service.dp(HOST_TOOLBAR_DP - 8)
        addView(reset, LinearLayout.LayoutParams(WRAP_CONTENT, chipHeight))
        addView(handle, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        addView(done, LinearLayout.LayoutParams(WRAP_CONTENT, chipHeight))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildFooter(): View = footer.apply {
        gravity = Gravity.CENTER
        visibility = View.GONE
        contentDescription = "Pegangan ukuran keyboard melayang. Geser untuk ubah lebar dan tinggi."
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, service.dp(HOST_FOOTER_DP))
        val bar = View(service).apply {
            background = service.roundedBackground(Palette.accent, Palette.accent, 2)
        }
        addView(bar, LinearLayout.LayoutParams(service.dp(HOST_PILL_WIDTH_DP), service.dp(HOST_PILL_HEIGHT_DP)))
        setOnTouchListener { _, event -> onFooterTouch(event) }
    }

    private fun onGripTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                startKeyDp = activeKeyDp
                startX = if (floatX == HOST_UNSET) 0 else floatX
                startY = if (floatY == HOST_UNSET) 0 else floatY
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (!dragging && hypot(dx, dy) > touchSlop) dragging = true
                if (dragging) {
                    if (floating) moveTo(startX + dx.toInt(), startY + dy.toInt()) else resizeDocked(dy)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) save()
                dragging = false
            }
        }
        return true
    }

    private fun onFooterTouch(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                startKeyDp = activeKeyDp
                startWidthPx = floatWidthPx()
            }
            MotionEvent.ACTION_MOVE -> resizeFloating(event.rawX - downX, event.rawY - downY)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> save()
        }
        return true
    }
}
