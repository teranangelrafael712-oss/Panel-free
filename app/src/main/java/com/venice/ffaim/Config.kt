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
    var testMode = false
    var afk = false
    var afkInterval = 1200
    var headOffset = 6

    fun load(c: Context) {
        val sp = c.getSharedPreferences(P, Context.MODE_PRIVATE)
        fovRadius = sp.getInt("fov", 220)
        smoothing = sp.getFloat("smoothing", 0.35f)
        deadzone = sp.getFloat("deadzone", 3f)
        maxStep = sp.getFloat("maxStep", 45f)
        armed = sp.getBoolean("armed", true)
        antenna = sp.getBoolean("antenna", true)
        testMode = sp.getBoolean("testMode", false)
        afk = sp.getBoolean("afk", false)
        afkInterval = sp.getInt("afkInterval", 1200)
        headOffset = sp.getInt("headOffset", 6)
    }

    fun save(c: Context) {
        c.getSharedPreferences(P, Context.MODE_PRIVATE).edit()
            .putInt("fov", fovRadius)
            .putFloat("smoothing", smoothing)
            .putFloat("deadzone", deadzone)
            .putFloat("maxStep", maxStep)
            .putBoolean("armed", armed)
            .putBoolean("antenna", antenna)
            .putBoolean("testMode", testMode)
            .putBoolean("afk", afk)
            .putInt("afkInterval", afkInterval)
            .putInt("headOffset", headOffset)
            .apply()
    }
}
