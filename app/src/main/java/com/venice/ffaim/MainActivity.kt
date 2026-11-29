package com.venice.ffaim

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private val projReq = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Config.load(this)
        setContentView(R.layout.activity_main)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2001)
        }

        findViewById<Button>(R.id.btnOverlay).setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }
        findViewById<Button>(R.id.btnAccess).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        findViewById<Button>(R.id.btnStart).setOnClickListener {
            val mpm = getSystemService(MediaProjectionManager::class.java)
            @Suppress("DEPRECATION")
            startActivityForResult(mpm.createScreenCaptureIntent(), projReq)
        }
        findViewById<Button>(R.id.btnStop).setOnClickListener {
            startService(Intent(this, AimService::class.java).setAction("STOP"))
        }
        findViewById<Button>(R.id.btnTest).setOnClickListener {
            Config.testMode = !Config.testMode
            Config.save(this)
        }
        findViewById<Button>(R.id.btnAfk).setOnClickListener {
            Config.afk = !Config.afk
            Config.save(this)
        }
        findViewById<Button>(R.id.btnAntenna).setOnClickListener {
            Config.antenna = !Config.antenna
            Config.save(this)
        }

        bindSlider(R.id.skFov, R.id.tvFov, "FOV: ") { p ->
            Config.fovRadius = 80 + p * 4
            Config.save(this)
        }
        bindSlider(R.id.skSmooth, R.id.tvSmooth, "Suavizado: ") { p ->
            Config.smoothing = 0.10f + p / 100f
            Config.save(this)
        }
        bindSlider(R.id.skHead, R.id.tvHead, "Altura cabeza (px): ") { p ->
            Config.headOffset = p
            Config.save(this)
        }
        bindSlider(R.id.skAfk, R.id.tvAfk, "Intervalo AFK (ms): ") { p ->
            Config.afkInterval = 400 + p * 40
            Config.save(this)
        }
    }

    private fun bindSlider(sk: Int, label: Int, prefix: String, apply: (Int) -> Unit) {
        val bar = findViewById<SeekBar>(sk)
        val tv = findViewById<TextView>(label)
        tv.text = "$prefix${bar.progress}"
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                tv.text = "$prefix$p"
                apply(p)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == projReq && resultCode == Activity.RESULT_OK && data != null) {
            val i = Intent(this, AimService::class.java)
                .putExtra("code", resultCode)
                .putExtra("data", data)
            startForegroundService(i)
        }
    }
}
