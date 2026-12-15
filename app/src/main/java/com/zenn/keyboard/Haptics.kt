package com.zenn.keyboard

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

private const val HAPTIC_PREFS = "layout"
private const val HAPTIC_KEY = "haptic_level"
private const val HAPTIC_DEFAULT_LEVEL = 2

// Getar saat menekan tombol. Memakai motor getar langsung (tidak tergantung pengaturan
// "getar sentuh" sistem) dan dijalankan di thread lain supaya mengetik cepat tidak tersendat.
object Haptics {
    val labels = listOf("Mati", "Ringan", "Sedang", "Kuat")
    private val durationsMs = longArrayOf(0, 12, 20, 32)
    private val amplitudes = intArrayOf(0, 70, 130, 230)

    private var vibrator: Vibrator? = null
    private var worker: Handler? = null
    private var prefs: SharedPreferences? = null
    private var amplitudeControl = false

    var level = HAPTIC_DEFAULT_LEVEL
        private set

    // Dipanggil sekali saat keyboard dibuat
    fun attach(context: Context) {
        val app = context.applicationContext
        val saved = app.getSharedPreferences(HAPTIC_PREFS, Context.MODE_PRIVATE)
        prefs = saved
        level = saved.getInt(HAPTIC_KEY, HAPTIC_DEFAULT_LEVEL).coerceIn(0, labels.lastIndex)
        val motor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            app.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator = motor
        amplitudeControl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            motor?.hasAmplitudeControl() == true
        if (worker == null) {
            worker = Handler(HandlerThread("zenn-haptic").apply { start() }.looper)
        }
    }

    fun tap() {
        if (level == 0) return
        val motor = vibrator ?: return
        worker?.post { buzz(motor) }
    }

    // Mati -> Ringan -> Sedang -> Kuat -> Mati; mengembalikan nama tingkat baru
    fun cycle(): String {
        level = (level + 1) % labels.size
        prefs?.edit()?.putInt(HAPTIC_KEY, level)?.apply()
        tap()
        return labels[level]
    }

    private fun buzz(motor: Vibrator) {
        val ms = durationsMs[level]
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val amplitude = if (amplitudeControl) amplitudes[level] else VibrationEffect.DEFAULT_AMPLITUDE
            motor.vibrate(VibrationEffect.createOneShot(ms, amplitude))
        } else {
            @Suppress("DEPRECATION")
            motor.vibrate(ms)
        }
    }
}
