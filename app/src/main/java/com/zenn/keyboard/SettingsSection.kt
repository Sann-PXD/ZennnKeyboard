package com.zenn.keyboard

import android.content.Context
import android.view.View
import android.widget.LinearLayout

private const val SETTING_HEIGHT_DP = 44
private const val SETTING_GAP_DP = 3

// Hal yang bisa diubah dari menu ☰; dipenuhi oleh KeyboardHost
interface LayoutControls {
    val isLandscape: Boolean
    val isFloating: Boolean
    val isSplit: Boolean
    fun startResize()
    fun toggleFloating()
    fun toggleSplit()
}

// Bagian "Pengaturan" di paling atas menu ☰: ubah ukuran, menempel/melayang,
// getar, dan (hanya landscape) susunan huruf satu atau terpisah
class SettingsSection(
    private val context: Context,
    private val controls: () -> LayoutControls?,
) {
    val view = LinearLayout(context)

    private val resize = context.buildChip("Ubah ukuran", "Ubah tinggi dan ukuran keyboard") {
        controls()?.startResize()
    }
    private val mode = context.buildChip("", "Ganti menempel atau melayang") {
        controls()?.toggleFloating()
    }
    private val haptic = context.buildChip("", "Ganti kekuatan getar") {
        Haptics.cycle()
        refresh()
    }
    private val split = context.buildChip("", "Ganti susunan huruf di landscape") {
        controls()?.toggleSplit()
    }

    init {
        view.orientation = LinearLayout.VERTICAL
        view.addView(context.buildSectionTitle("Pengaturan"))
        view.addView(row(resize, mode))
        view.addView(row(haptic, split))
        refresh()
    }

    // Label tombol mengikuti keadaan terkini; dipanggil tiap menu dibuka
    fun refresh() {
        val current = controls()
        mode.text = if (current?.isFloating == true) "Mode: Melayang" else "Mode: Menempel"
        haptic.text = "Getar: ${Haptics.labels[Haptics.level]}"
        split.text = if (current?.isSplit == true) "Huruf: Terpisah" else "Huruf: Satu"
        // Susunan terpisah hanya ada di landscape; di portrait tombolnya disembunyikan
        split.visibility = if (current?.isLandscape == true) View.VISIBLE else View.INVISIBLE
    }

    private fun row(first: View, second: View): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        listOf(first, second).forEach { chip ->
            val params = LinearLayout.LayoutParams(0, context.dp(SETTING_HEIGHT_DP), 1f).apply {
                val gap = context.dp(SETTING_GAP_DP)
                setMargins(gap, gap, gap, gap)
            }
            addView(chip, params)
        }
    }
}
