package com.zenn.keyboard

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max

// Penanda untuk celah tengah keyboard terpisah: sentuhan di sana tidak diteruskan ke tombol
const val KEY_GAP_TAG = "gap"

// Baris tombol yang menangkap sentuhan sendiri: setiap jari yang menyentuh baris ini
// diteruskan ke tombol terdekat. Jadi celah antartombol, tepi baris, dan jari kedua
// yang mendarat saat jari pertama masih menekan tidak lagi hilang.
class KeyRow(context: Context) : LinearLayout(context) {
    // id jari -> tombol yang sedang ditekan jari itu
    private val held = HashMap<Int, View>()

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                if (inCenterGap(event.getX(index))) return false
                val key = nearestKey(event.getX(index)) ?: return false
                held[event.getPointerId(index)] = key
                send(key, MotionEvent.ACTION_DOWN)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                held.remove(event.getPointerId(event.actionIndex))?.let { send(it, MotionEvent.ACTION_UP) }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                releaseAll()
                return true
            }
        }
        return held.isNotEmpty()
    }

    override fun onDetachedFromWindow() {
        releaseAll()
        super.onDetachedFromWindow()
    }

    private fun inCenterGap(x: Float): Boolean {
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.tag == KEY_GAP_TAG && x >= child.left && x <= child.right) return true
        }
        return false
    }

    // Tombol dengan jarak horizontal paling dekat ke titik sentuh (0 kalau tepat di dalamnya)
    private fun nearestKey(x: Float): View? {
        var best: View? = null
        var bestGap = Float.MAX_VALUE
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child !is TextView || child.visibility != View.VISIBLE || child.width == 0) continue
            val gap = max(max(child.left - x, x - child.right), 0f)
            if (gap < bestGap) {
                bestGap = gap
                best = child
            }
        }
        return best
    }

    private fun releaseAll() {
        val keys = held.values.toList()
        held.clear()
        keys.forEach { send(it, MotionEvent.ACTION_CANCEL) }
    }

    // Sentuhan buatan ke tengah tombol; pendengar tombol hanya membaca jenis aksinya
    private fun send(key: View, action: Int) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(now, now, action, key.width / 2f, key.height / 2f, 0)
        key.dispatchTouchEvent(event)
        event.recycle()
    }
}
