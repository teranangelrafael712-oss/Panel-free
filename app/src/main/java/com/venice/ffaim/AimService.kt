package com.venice.ffaim

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.RectF
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import org.opencv.core.Mat
import kotlin.concurrent.thread
import kotlin.math.hypot

class AimService : Service() {

    private lateinit var wm: WindowManager
    private var overlay: OverlayView? = null
    private var capture: Capture? = null
    private var projection: MediaProjection? = null
    private var running = false
    private var aimX = 0f
    private var aimY = 0f

    override fun onCreate() {
        super.onCreate()
        Config.load(this)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        startForeground(1, buildNotification())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        if (running) return START_STICKY
        val code = intent?.getIntExtra("code", -1) ?: -1
        val data = intent?.getParcelableExtra<Intent>("data")
        if (code < 0 || data == null) { stopSelf(); return START_NOT_STICKY }

        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mpm.getMediaProjection(code, data)
        addOverlay()
        running = true
        startLoop()
        return START_STICKY
    }

    private fun addOverlay() {
        val v = OverlayView(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        wm.addView(v, lp)
        overlay = v
    }

    private fun startLoop() {
        val cap = Capture(this, projection!!)
        capture = cap
        cap.start { frame -> onFrame(frame) }
    }

    private fun onFrame(frame: Mat) {
        val cap = capture ?: return
        if (cap.screenW == 0) return
        val sx = cap.screenW.toFloat() / cap.capW
        val sy = cap.screenH.toFloat() / cap.capH
        val det = Detector(sx, sy)
        val targets = det.detect(frame)

        overlay?.update(targets, Config.fovRadius)

        if (!Config.armed) { AimAccessibilityService.instance?.end(); return }
        val a11y = AimAccessibilityService.instance ?: return

        val cx = cap.screenW / 2f
        val cy = cap.screenH / 2f
        var best: RectF? = null
        var bestD = Config.fovRadius.toFloat()
        for (t in targets) {
            val d = hypot(t.centerX() - cx, t.top - cy)
            if (d < bestD) { best = t; bestD = d }
        }

        if (best == null) { a11y.end(); aimX = cx; aimY = cy; return }

        if (aimX == 0f) { aimX = cx; aimY = cy; a11y.begin(cx, cy) }

        val dx = (best.centerX() - aimX).coerceIn(-Config.maxStep, Config.maxStep)
        val dy = (best.top - aimY).coerceIn(-Config.maxStep, Config.maxStep)
        if (hypot(dx, dy) < Config.deadzone) return

        aimX += dx * Config.smoothing
        aimY += dy * Config.smoothing
        a11y.moveTo(aimX, aimY)
    }

    private fun buildNotification(): Notification {
        val ch = "ffaim"
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(ch, "FF Aim", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(
            this, 0, Intent(this, AimService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, ch)
            .setContentTitle(getString(R.string.notif_title))
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Detener", stop).build())
            .build()
    }

    override fun onDestroy() {
        running = false
        AimAccessibilityService.instance?.end()
        capture?.stop()
        projection?.stop()
        overlay?.let { runCatching { wm.removeView(it) } }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
