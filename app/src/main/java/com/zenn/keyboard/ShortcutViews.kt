package com.zenn.keyboard

import android.content.Context
import android.text.TextUtils
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

private const val CHIP_HEIGHT_DP = 44
private const val CHIP_GAP_DP = 3
private const val PANEL_COLUMNS = 4
private const val BAR_CHIP_HEIGHT_DP = 40
private const val BAR_CHIP_GAP_DP = 3
private const val BAR_TEXT_SP = 14f
private const val BAR_ICON_SP = 18f
private const val EMAIL_TEXT_SP = 14f

// Judul kecil untuk tiap kelompok di panel
fun Context.buildSectionTitle(text: String): TextView = TextView(this).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
    setTextColor(Palette.textDim)
    isAllCaps = true
    letterSpacing = 0.08f
    setPadding(dp(8), dp(10), 0, dp(2))
}

// Satu baris tetap tanpa geser: menu (☰), riwayat, terjemahan, kursor kiri/kanan.
// Pintasan lain ada di panel ☰. Di kolom email muncul baris kedua berisi saran email.
class ShortcutBar(
    private val context: Context,
    onShortcut: (Shortcut) -> Unit,
    onToggleShortcuts: () -> Unit,
    onToggleClipboard: () -> Unit,
    onToggleTranslate: () -> Unit,
    private val onEmailPick: (String) -> Unit,
    private val onEmailSetup: () -> Unit,
) {
    val view = LinearLayout(context)

    private val menuButton = context.buildChip("☰", "Buka semua pintasan", KeyStyle.ACCENT) {
        onToggleShortcuts()
    }
    private val emailStrip = LinearLayout(context)
    private val emailScroller = HorizontalScrollView(context)
    private val emailRow = LinearLayout(context)

    init {
        view.orientation = LinearLayout.VERTICAL

        // Dua item terakhir Shortcuts.quick adalah ← dan →
        val arrows = Shortcuts.quick.takeLast(2)
        val top = listOf(
            menuButton,
            tool("Klip", "Riwayat clipboard", onToggleClipboard),
            tool("Trans", "Terjemahan", onToggleTranslate),
        ) + arrows.map { chipFor(it, onShortcut) }

        // Baris saran email disembunyikan sampai kolom email aktif
        emailScroller.isHorizontalScrollBarEnabled = false
        emailScroller.overScrollMode = View.OVER_SCROLL_NEVER
        emailScroller.addView(emailStrip)
        emailRow.orientation = LinearLayout.HORIZONTAL
        emailRow.visibility = View.GONE
        emailRow.addView(emailScroller, LinearLayout.LayoutParams(0, context.dp(BAR_CHIP_HEIGHT_DP), 1f))

        view.addView(row(top))
        view.addView(emailRow)
    }

    fun setMode(mode: PanelMode) {
        val open = mode != PanelMode.NONE
        menuButton.text = if (open) "ABC" else "☰"
        menuButton.contentDescription = if (open) "Kembali ke keyboard" else "Buka semua pintasan"
    }

    // null = bukan kolom email (baris saran disembunyikan); daftar = tampilkan saran email
    fun setEmailSuggestions(emails: List<String>?) {
        emailRow.visibility = if (emails != null) View.VISIBLE else View.GONE
        emailStrip.removeAllViews()
        if (emails == null) return

        emails.forEach { email ->
            emailStrip.addView(emailChip(email, "Pakai email $email") { onEmailPick(email) }, emailParams())
        }
        // Belum ada email tersimpan: chip ini mengajak menambah; sudah ada: jadi tombol tambah
        val addLabel = if (emails.isEmpty()) "+ Tambah email dari akun HP" else "+"
        emailStrip.addView(emailChip(addLabel, "Tambah email") { onEmailSetup() }, emailParams())
    }

    private fun tool(label: String, description: String, onClick: () -> Unit): TextView =
        context.buildChip(label, description) { onClick() }

    private fun chipFor(shortcut: Shortcut, onShortcut: (Shortcut) -> Unit): TextView =
        context.buildChip(shortcut.label, shortcut.description) { onShortcut(shortcut) }

    private fun emailChip(label: String, description: String, onClick: () -> Unit): TextView =
        context.buildChip(label, description) { onClick() }.apply {
            maxLines = 1
            setPadding(context.dp(12), 0, context.dp(12), 0)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, EMAIL_TEXT_SP)
        }

    private fun emailParams() =
        LinearLayout.LayoutParams(WRAP_CONTENT, context.dp(BAR_CHIP_HEIGHT_DP)).apply {
            val gap = context.dp(BAR_CHIP_GAP_DP)
            setMargins(gap, gap, gap, gap)
        }

    // Semua chip berbagi lebar baris sama rata, jadi tidak perlu digeser
    private fun row(chips: List<TextView>): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        chips.forEach { chip ->
            val isIcon = chip.text.length == 1
            chip.minWidth = 0
            chip.maxLines = 1
            chip.setPadding(context.dp(2), 0, context.dp(2), 0)
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isIcon) BAR_ICON_SP else BAR_TEXT_SP)
            val params = LinearLayout.LayoutParams(0, context.dp(BAR_CHIP_HEIGHT_DP), 1f).apply {
                val gap = context.dp(BAR_CHIP_GAP_DP)
                setMargins(gap, gap, gap, gap)
            }
            addView(chip, params)
        }
    }
}

// Panel menu ☰: pengaturan di atas, lalu semua pintasan dikelompokkan, 4 kolom, bisa di-scroll
class ShortcutPanel(
    private val context: Context,
    header: View?,
    private val onShortcut: (Shortcut) -> Unit,
) {
    val view = ScrollView(context)

    init {
        view.isVerticalScrollBarEnabled = false
        view.overScrollMode = View.OVER_SCROLL_NEVER

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(2), 0, context.dp(2), context.dp(6))
        }
        // Bagian Pengaturan (ubah ukuran, getar, dll.) berada di paling atas
        header?.let { content.addView(it) }
        Shortcuts.groups.forEach { group ->
            content.addView(context.buildSectionTitle(group.title))
            group.items.chunked(PANEL_COLUMNS).forEach { content.addView(row(it)) }
        }
        view.addView(content)
    }

    private fun row(items: List<Shortcut>): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        items.forEach { addView(chip(it), cellParams()) }
        // Sel kosong agar baris terakhir tetap rata kolomnya
        repeat(PANEL_COLUMNS - items.size) { addView(View(context), cellParams()) }
    }

    private fun chip(shortcut: Shortcut): TextView =
        context.buildChip(shortcut.label, shortcut.description) { onShortcut(shortcut) }.apply {
            setPadding(context.dp(4), 0, context.dp(4), 0)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

    private fun cellParams() =
        LinearLayout.LayoutParams(0, context.dp(CHIP_HEIGHT_DP), 1f).apply {
            val gap = context.dp(CHIP_GAP_DP)
            setMargins(gap, gap, gap, gap)
        }
}
