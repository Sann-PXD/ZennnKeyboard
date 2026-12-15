package com.zenn.keyboard

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView

private const val DOUBLE_TAP_MS = 400L
private const val SYMBOLS_KEY_WEIGHT = 1.4f
private const val EMOJI_KEY_WEIGHT = 1.2f
private const val SPACE_WEIGHT = 3.9f

// Susunan terpisah (landscape): tiap sisi berbobot total 6,5 supaya celah tengah lurus
private const val SPLIT_GAP_WEIGHT = 3f

enum class ShiftState { OFF, ONCE, LOCK }

// Area tombol ketik: angka, huruf, shift, backspace, spasi, enter, tombol ?123 dan emoji.
// Susunan bisa satu keyboard penuh atau terpisah dua (celah di tengah).
class TypingKeys(
    private val context: Context,
    private val listener: KeyboardUi.Listener,
    private val onOpenSymbols: () -> Unit,
    private val onOpenEmoji: () -> Unit,
) {
    val view = LinearLayout(context)
    private val handler = Handler(Looper.getMainLooper())
    private val letterKeys = mutableListOf<Pair<TextView, Char>>()
    private var shiftKey: TextView? = null
    private var shift = ShiftState.OFF
    private var lastShiftTap = 0L
    private var split = false

    init {
        view.orientation = LinearLayout.VERTICAL
        build()
    }

    fun resetShift() = setShift(ShiftState.OFF)

    // Ganti susunan; status shift dipertahankan
    fun setSplit(enabled: Boolean) {
        if (enabled == split) return
        split = enabled
        view.removeAllViews()
        letterKeys.clear()
        shiftKey = null
        build()
        setShift(shift)
    }

    private fun build() = if (split) buildSplit() else buildNormal()

    private fun buildNormal() {
        view.addView(row { "1234567890".forEach { addView(textKey(it.toString())) } })
        view.addView(row { "qwertyuiop".forEach { addView(letterKey(it)) } })
        view.addView(
            row {
                addView(spacer(0.5f))
                "asdfghjkl".forEach { addView(letterKey(it)) }
                addView(spacer(0.5f))
            },
        )
        view.addView(
            row {
                addView(shiftKeyView(1.5f))
                "zxcvbnm".forEach { addView(letterKey(it)) }
                addView(backspaceKey(1.5f))
            },
        )
        view.addView(
            row {
                addView(chipKey("?123", "Simbol dan angka", SYMBOLS_KEY_WEIGHT, 14f, onOpenSymbols))
                addView(chipKey("😀", "Emoji", EMOJI_KEY_WEIGHT, 18f, onOpenEmoji))
                addView(textKey(","))
                addView(spaceKey(SPACE_WEIGHT))
                addView(textKey("."))
                addView(enterKey(1.5f))
            },
        )
    }

    private fun buildSplit() {
        view.addView(
            splitRow(
                left = "12345".map { textKey(it.toString()) },
                right = "67890".map { textKey(it.toString()) },
                leftPad = 1.5f,
                rightPad = 1.5f,
            ),
        )
        view.addView(
            splitRow(
                left = "qwert".map { letterKey(it) },
                right = "yuiop".map { letterKey(it) },
                leftPad = 1.5f,
                rightPad = 1.5f,
            ),
        )
        view.addView(
            splitRow(
                left = "asdfg".map { letterKey(it) },
                right = "hjkl".map { letterKey(it) },
                leftPad = 1.5f,
                rightPad = 2.5f,
            ),
        )
        view.addView(
            splitRow(
                left = listOf(shiftKeyView(1.5f)) + "zxcvb".map { letterKey(it) },
                right = listOf(letterKey('n'), letterKey('m'), textKey(","), textKey("?"), backspaceKey(2.5f)),
            ),
        )
        view.addView(
            splitRow(
                left = listOf(
                    chipKey("?123", "Simbol dan angka", 1.5f, 14f, onOpenSymbols),
                    chipKey("😀", "Emoji", 1.5f, 18f, onOpenEmoji),
                    spaceKey(3.5f),
                ),
                right = listOf(spaceKey(3.5f), textKey("."), enterKey(2f)),
            ),
        )
    }

    // Dua sisi dipisah celah tengah; spacer di tepi luar menyamakan lebar kedua sisi
    private fun splitRow(
        left: List<View>,
        right: List<View>,
        leftPad: Float = 0f,
        rightPad: Float = 0f,
    ): LinearLayout = row {
        if (leftPad > 0f) addView(spacer(leftPad))
        left.forEach { addView(it) }
        addView(centerGap())
        right.forEach { addView(it) }
        if (rightPad > 0f) addView(spacer(rightPad))
    }

    private fun key(
        label: String,
        description: String,
        weight: Float = 1f,
        style: KeyStyle = KeyStyle.NORMAL,
        repeatable: Boolean = false,
        onPress: () -> Unit,
    ): TextView = context.buildKey(handler, label, description, weight, style, repeatable, onPress)

    private fun shiftKeyView(weight: Float): TextView {
        val shiftView = key("⇧", "Shift", weight, KeyStyle.ACTION, onPress = { onShiftTap() })
        shiftKey = shiftView
        return shiftView
    }

    private fun backspaceKey(weight: Float): TextView =
        key("⌫", "Hapus", weight, KeyStyle.ACTION, repeatable = true, onPress = { listener.onBackspace() })

    private fun spaceKey(weight: Float): TextView =
        key("Zenn", "Spasi", weight, onPress = { listener.onText(" ") })

    private fun enterKey(weight: Float): TextView =
        key("↵", "Enter", weight, KeyStyle.ACCENT, onPress = { listener.onEnter() })

    // Aktif saat jari dilepas, supaya panel yang terbuka tidak menangkap sisa sentuhan
    private fun chipKey(
        label: String,
        description: String,
        weight: Float,
        textSp: Float,
        onClick: () -> Unit,
    ): TextView =
        context.buildChip(label, description, KeyStyle.ACTION) { onClick() }.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(0, context.dp(KEY_HEIGHT_DP), weight).apply {
                val gap = context.dp(KEY_GAP_DP)
                setMargins(gap, gap, gap, gap)
            }
        }

    // KeyRow meneruskan sentuhan di celah antartombol ke tombol terdekat
    private fun row(block: LinearLayout.() -> Unit): LinearLayout =
        KeyRow(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
            block()
        }

    private fun spacer(weight: Float): View = View(context).apply {
        layoutParams = LinearLayout.LayoutParams(0, 0, weight)
    }

    // Celah tengah keyboard terpisah; ditandai agar KeyRow tidak menganggapnya tombol
    private fun centerGap(): View = View(context).apply {
        tag = KEY_GAP_TAG
        layoutParams = LinearLayout.LayoutParams(0, 0, SPLIT_GAP_WEIGHT)
    }

    private fun textKey(text: String): TextView =
        key(label = text, description = text, onPress = { listener.onText(text) })

    private fun letterKey(letter: Char): TextView {
        val keyView = key(
            label = letter.toString(),
            description = letter.toString(),
            onPress = { commitLetter(letter) },
        )
        letterKeys.add(keyView to letter)
        return keyView
    }

    private fun commitLetter(letter: Char) {
        val out = if (shift == ShiftState.OFF) letter.toString() else letter.uppercaseChar().toString()
        listener.onText(out)
        if (shift == ShiftState.ONCE) setShift(ShiftState.OFF)
    }

    private fun onShiftTap() {
        val now = SystemClock.uptimeMillis()
        val next = when (shift) {
            ShiftState.OFF -> ShiftState.ONCE
            // Ketuk dua kali cepat = caps lock
            ShiftState.ONCE -> if (now - lastShiftTap < DOUBLE_TAP_MS) ShiftState.LOCK else ShiftState.OFF
            ShiftState.LOCK -> ShiftState.OFF
        }
        lastShiftTap = now
        setShift(next)
    }

    private fun setShift(state: ShiftState) {
        shift = state
        val upper = state != ShiftState.OFF
        letterKeys.forEach { (keyView, letter) ->
            keyView.text = if (upper) letter.uppercaseChar().toString() else letter.toString()
        }
        shiftKey?.apply {
            text = if (state == ShiftState.LOCK) "⇪" else "⇧"
            setTextColor(if (state == ShiftState.OFF) Palette.text else Palette.accent)
        }
    }
}
