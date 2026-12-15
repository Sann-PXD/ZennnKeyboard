package com.zenn.keyboard

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo

private const val PASTE_CHUNK = 20_000

class KeyboardService : InputMethodService(), KeyboardUi.Listener {
    private var ui: KeyboardUi? = null
    private var host: KeyboardHost? = null

    // True setelah tampilan keyboard dibuat ulang (mis. layar diputar): perlu reset walau "restarting"
    private var freshUi = false
    private lateinit var history: ClipboardHistory
    private val runner = ShortcutRunner { currentInputConnection }

    override fun onCreate() {
        super.onCreate()
        Haptics.attach(this)
        history = ClipboardHistory(this)
        history.start()
    }

    override fun onDestroy() {
        host?.destroy()
        history.stop()
        super.onDestroy()
    }

    // Landscape: jangan ganti layar dengan kolom teks bawaan yang menutupi seluruh layar
    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        host?.destroy()
        val built = KeyboardUi(this, this, history)
        val newHost = KeyboardHost(this, built)
        built.controls = newHost
        ui = built
        host = newHost
        freshUi = true
        return newHost.view
    }

    override fun onWindowShown() {
        super.onWindowShown()
        host?.onShown()
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        host?.onHidden()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Aplikasi yang memulai ulang input di kolom yang sama (sering terjadi saat mengetik)
        // tidak boleh mereset shift, menutup panel, atau membaca ulang clipboard
        if (!restarting || freshUi) {
            freshUi = false
            // Tangkap salinan terakhir yang dibuat saat keyboard lain aktif
            history.captureCurrent()
            ui?.reset()
        }
        host?.refreshMetrics()
        // Setelah rotasi layar, jendela tidak melaporkan "tampil" lagi
        host?.onShown()
    }

    override fun onText(text: String) {
        val ic = currentInputConnection ?: return
        // Teks sangat panjang dikirim bertahap (batas transaksi sistem sekitar 1 MB)
        var start = 0
        while (start < text.length) {
            var end = minOf(start + PASTE_CHUNK, text.length)
            if (end < text.length && Character.isHighSurrogate(text[end - 1])) end--
            ic.commitText(text.substring(start, end), 1)
            start = end
        }
    }

    // Tombol DEL dikirim searah tanpa menunggu balasan aplikasi (lebih cepat daripada
    // membaca teks terpilih dulu). Menghapus pilihan kalau ada, kalau tidak 1 karakter.
    override fun onBackspace() {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL, 0))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL, 0))
    }

    override fun onEnter() {
        val ic = currentInputConnection ?: return
        val options = currentInputEditorInfo?.imeOptions ?: 0
        val action = options and EditorInfo.IME_MASK_ACTION
        val isMultiLine = (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val hasAction = action != EditorInfo.IME_ACTION_NONE &&
            action != EditorInfo.IME_ACTION_UNSPECIFIED
        if (hasAction && !isMultiLine) {
            ic.performEditorAction(action)
        } else {
            ic.commitText("\n", 1)
        }
    }

    override fun onShortcut(shortcut: Shortcut) {
        runner.run(shortcut.action)
    }
}
