package com.venice.ffaim

import android.content.Context

object Config {
    private const val P = "ffaim"

    var fovRadius = 220
    var smoothing = 0.35f
    var deadzone = 3f
    var maxStep = 45f
    var armed = true
    var antenna = true

    fun load(c: Context) {
        val sp = c.getSharedPreferences(P, Context.MODE_PRIVATE)
        fovRadius = sp.getInt("fov", 220)
        smoothing = sp.getFloat("smoothing", 0.35f)
        deadzone = sp.getFloat("deadzone", 3f)
        maxStep = sp.getFloat("maxStep", 45f)
        armed = sp.getBoolean("armed", true)
        antenna = sp.getBoolean("antenna", true)
    }

    fun save(c: Context) {
        c.getSharedPreferences(P, Context.MODE_PRIVATE).edit()
            .putInt("fov", fovRadius)
            .putFloat("smoothing", smoothing)
            .putFloat("deadzone", deadzone)
            .putFloat("maxStep", maxStep)
            .putBoolean("armed", armed)
            .putBoolean("antenna", antenna)
            .apply()
    }
}
