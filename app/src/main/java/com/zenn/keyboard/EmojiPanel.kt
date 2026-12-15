package com.zenn.keyboard

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

private const val COLUMNS = 8
private const val CELL_HEIGHT_DP = 44
private const val CELL_TEXT_SP = 26f
private const val TAB_HEIGHT_DP = 44
private const val TAB_GAP_DP = 2
private const val TAB_ICON_SP = 18f
private const val BACKSPACE_WIDTH_DP = 56

// Panel emoji: daftar bergulir berkelompok (tiap kelompok punya judul) di atas,
// baris kategori di bawah (ABC | kategori | ⌫).
// Tahan emoji = sematkan/lepas sematan. Yang disematkan selalu di awal "Terbaru".
class EmojiPanel(
    private val context: Context,
    private val recents: EmojiRecents,
    private val onEmoji: (String) -> Unit,
    private val onBackspace: () -> Unit,
    private val onClose: () -> Unit,
) {
    val view = LinearLayout(context)

    private val handler = Handler(Looper.getMainLooper())
    private val adapter = EmojiAdapter(
        context,
        isPinned = { recents.isPinned(it) },
        onPick = { emoji -> pick(emoji) },
        onHold = { emoji -> togglePin(emoji) },
    )
    private val list = ListView(context)
    private val tabs = linkedMapOf<EmojiCategory, TextView>()
    private var current = EmojiCategory.FACES

    init {
        view.orientation = LinearLayout.VERTICAL

        list.divider = null
        list.dividerHeight = 0
        list.selector = ColorDrawable(Color.TRANSPARENT)
        list.isVerticalScrollBarEnabled = false
        list.overScrollMode = View.OVER_SCROLL_NEVER
        list.adapter = adapter

        // Tampilan kosong untuk "Terbaru" saat belum ada riwayat
        val empty = TextView(context).apply {
            text = "Belum ada emoji terbaru.\nPilih emoji, atau tahan emoji untuk menyematkannya."
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(Palette.textDim)
        }
        list.emptyView = empty

        val body = FrameLayout(context)
        body.addView(list, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        body.addView(empty, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        view.addView(body, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        view.addView(buildTabRow(), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        select(EmojiCategory.FACES)
    }

    // Dipanggil saat panel dibuka: mulai dari "Terbaru" kalau sudah ada riwayat atau sematan
    fun show() {
        select(if (recents.snapshot().isEmpty()) EmojiCategory.FACES else EmojiCategory.RECENT)
    }

    private fun pick(emoji: String) {
        Haptics.tap()
        recents.add(emoji)
        onEmoji(emoji)
    }

    private fun togglePin(emoji: String) {
        Haptics.tap()
        recents.togglePin(emoji)
        // "Terbaru" berubah urutan; kategori lain cukup digambar ulang agar posisi scroll tetap
        if (current == EmojiCategory.RECENT) select(EmojiCategory.RECENT) else adapter.notifyDataSetChanged()
    }

    private fun select(category: EmojiCategory) {
        current = category
        adapter.submit(rowsFor(category))
        list.setSelection(0)
        tabs.forEach { (key, tab) -> styleTab(tab, key == category) }
    }

    // Judul kelompok lalu emoji disusun per baris (8 kolom)
    private fun rowsFor(category: EmojiCategory): List<EmojiRow> {
        val sections = if (category == EmojiCategory.RECENT) {
            recentSections()
        } else {
            EmojiCatalog.sections(category)
        }
        val rows = ArrayList<EmojiRow>()
        sections.forEach { section ->
            rows.add(EmojiRow(title = section.title))
            section.emojis.chunked(COLUMNS).forEach { rows.add(EmojiRow(cells = it)) }
        }
        return rows
    }

    private fun recentSections(): List<EmojiSection> {
        val (pinned, recent) = recents.snapshot().partition { recents.isPinned(it) }
        return listOfNotNull(
            if (pinned.isNotEmpty()) EmojiSection("Disematkan", pinned) else null,
            if (recent.isNotEmpty()) EmojiSection("Terbaru", recent) else null,
        )
    }

    private fun styleTab(tab: TextView, active: Boolean) {
        tab.background = if (active) {
            context.roundedBackground(Palette.accent, Palette.accentPressed)
        } else {
            context.roundedBackground(Palette.keyAction, Palette.keyPressed)
        }
    }

    private fun buildTabRow(): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(
            context.buildChip("ABC", "Kembali ke keyboard huruf") { onClose() },
            tabParams(),
        )

        val strip = LinearLayout(context)
        EmojiCategory.values().forEach { category ->
            val tab = context.buildChip(category.icon, category.title) { select(category) }
            tab.setTextSize(TypedValue.COMPLEX_UNIT_SP, TAB_ICON_SP)
            tabs[category] = tab
            strip.addView(tab, tabParams())
        }
        val scroller = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        scroller.addView(strip)
        row.addView(scroller, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

        // Backspace: tahan untuk menghapus cepat
        val backspace = context.buildKey(
            handler, "⌫", "Hapus", 1f, KeyStyle.ACTION, repeatable = true,
        ) { onBackspace() }
        val backspaceParams = LinearLayout.LayoutParams(
            context.dp(BACKSPACE_WIDTH_DP),
            context.dp(TAB_HEIGHT_DP),
        ).apply {
            val gap = context.dp(TAB_GAP_DP)
            setMargins(gap, gap, gap, gap)
        }
        row.addView(backspace, backspaceParams)
        return row
    }

    private fun tabParams() =
        LinearLayout.LayoutParams(WRAP_CONTENT, context.dp(TAB_HEIGHT_DP)).apply {
            val gap = context.dp(TAB_GAP_DP)
            setMargins(gap, gap, gap, gap)
        }
}

// Satu baris daftar: judul kelompok, atau sampai 8 emoji
private class EmojiRow(val title: String? = null, val cells: List<String> = emptyList())

private class EmojiAdapter(
    private val context: Context,
    private val isPinned: (String) -> Boolean,
    private val onPick: (String) -> Unit,
    private val onHold: (String) -> Unit,
) : BaseAdapter() {
    private var rows: List<EmojiRow> = emptyList()

    fun submit(list: List<EmojiRow>) {
        rows = list
        notifyDataSetChanged()
    }

    override fun getCount(): Int = rows.size

    override fun getItem(position: Int): EmojiRow = rows[position]

    override fun getItemId(position: Int): Long = position.toLong()

    override fun getViewTypeCount(): Int = 2

    override fun getItemViewType(position: Int): Int = if (rows[position].title != null) 0 else 1

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val row = rows[position]
        val title = row.title
        if (title != null) {
            val header = (convertView as? TextView) ?: context.buildSectionTitle("")
            header.text = title
            return header
        }
        val line = (convertView as? LinearLayout) ?: newCellRow()
        for (i in 0 until COLUMNS) bindCell(line.getChildAt(i) as TextView, row.cells.getOrNull(i))
        return line
    }

    private fun newCellRow(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = AbsListView.LayoutParams(MATCH_PARENT, context.dp(CELL_HEIGHT_DP))
        repeat(COLUMNS) {
            val cell = TextView(context).apply {
                gravity = Gravity.CENTER
                includeFontPadding = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, CELL_TEXT_SP)
            }
            addView(cell, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f))
        }
    }

    // Sel tanpa emoji (baris terakhir) dibiarkan kosong supaya kolom tetap rata
    private fun bindCell(cell: TextView, emoji: String?) {
        if (emoji == null) {
            cell.text = ""
            cell.background = null
            cell.setOnClickListener(null)
            cell.setOnLongClickListener(null)
            cell.isClickable = false
            cell.isLongClickable = false
            return
        }
        cell.text = emoji
        // Emoji yang disematkan diberi latar agar mudah dikenali; yang lain hanya berubah saat ditekan
        cell.background = if (isPinned(emoji)) {
            context.roundedBackground(Palette.key, Palette.keyPressed, 10)
        } else {
            context.roundedBackground(Color.TRANSPARENT, Palette.keyPressed, 10)
        }
        cell.setOnClickListener { onPick(emoji) }
        cell.setOnLongClickListener {
            onHold(emoji)
            true
        }
    }
}
