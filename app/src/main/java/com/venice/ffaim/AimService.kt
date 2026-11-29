package com.venice.ffaim

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import java.nio.ByteBuffer
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class AimAccessibilityService : AccessibilityService() {

    private var busy = false
    private var holding = false
    private var lastX = 0f
    private var lastY = 0f

    val isHolding: Boolean get() = holding

    override fun onServiceConnected() {
        instance = this
    }

    private fun dispatch(g: GestureDescription, onDone: (Boolean) -> Unit) {
        val ok = dispatchGesture(g, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                onDone(true)
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                onDone(false)
            }
        }, null)
        if (!ok) onDone(false)
    }

    fun tap(x: Float, y: Float, ms: Long = 45) {
        if (busy) return
        busy = true
        val p = Path().apply {
            moveTo(x, y)
            lineTo(x + 0.5f, y + 0.5f)
        }
        dispatch(
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(p, 0, ms))
                .build()
        ) { busy = false }
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long = 220) {
        if (busy) return
        busy = true
        val p = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        dispatch(
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(p, 0, ms))
                .build()
        ) { busy = false }
    }

    fun begin(x: Float, y: Float) {
        if (busy || holding) return
        lastX = x
        lastY = y
        val p = Path().apply {
            moveTo(x, y)
            lineTo(x + 0.5f, y + 0.5f)
        }
        busy = true
        dispatch(
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(p, 0, 1, true))
                .build()
        ) { done ->
            holding = done
            busy = false
        }
    }

    fun moveTo(x: Float, y: Float) {
        if (busy || !holding) return
        val p = Path().apply {
            moveTo(lastX, lastY)
            lineTo(x, y)
        }
        busy = true
        dispatch(
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(p, 0, 1, true))
                .build()
        ) { busy = false }
        lastX = x
        lastY = y
    }

    fun end() {
        if (!holding) return
        holding = false
        if (busy) return
        val p = Path().apply {
            moveTo(lastX, lastY)
            lineTo(lastX + 0.5f, lastY + 0.5f)
        }
        busy = true
        dispatch(
            GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(p, 0, 1, false))
                .build()
        ) { busy = false }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    companion object {
        @Volatile
        var instance: AimAccessibilityService? = null
    }
}

class AimService : Service() {

    private lateinit var wm: WindowManager
    private var overlay: OverlayView? = null
    private var capture: Capture? = null
    private var projection: MediaProjection? = null
    private var detector: Detector? = null
    private var running = false
    private var aimX = 0f
    private var aimY = 0f
    private var fps = 0
    private var frames = 0
    private var lastFpsAt = 0L
    private var lastAfkAt = 0L
    private var afkTicks = 0

    override fun onCreate() {
        super.onCreate()
        Config.load(this)
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_STICKY

        val code = intent?.getIntExtra("code", -1) ?: -1
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>("data")
        if (code < 0 || data == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        goForeground()
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = mpm.getMediaProjection(code, data)

        addOverlay()
        running = true
        lastFpsAt = System.currentTimeMillis()
        startLoop()
        return START_STICKY
    }

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("ffaim", "FF Aim", NotificationManager.IMPORTANCE_LOW)
        )
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, n)
        }
    }

    private fun addOverlay() {
        val v = OverlayView(this)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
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
        cap.start { buf, w, h, stride -> onFrame(buf, w, h, stride) }
    }

    private fun onFrame(buf: ByteBuffer, w: Int, h: Int, stride: Int) {
        val cap = capture ?: return
        if (cap.screenW == 0) return

        frames++
        val now = System.currentTimeMillis()
        if (now - lastFpsAt >= 1000) {
            fps = frames
            frames = 0
            lastFpsAt = now
        }

        val cx = cap.screenW / 2f
        val cy = cap.screenH / 2f

        var targets: List<RectF> = emptyList()
        var maskPx = 0
        var err = ""

        if (Config.testMode) {
            val t = now / 1000.0
            val ox = (sin(t * 1.4) * 240).toFloat()
            val oy = (cos(t * 0.9) * 140).toFloat()
            targets = listOf(RectF(cx + ox - 22, cy + oy - 45, cx + ox + 22, cy + oy))
        } else {
            try {
                val d = detector ?: Detector(
                    cap.screenW.toFloat() / w,
                    cap.screenH.toFloat() / h
                ).also { detector = it }
                targets = d.detect(buf, w, h, stride)
                maskPx = d.lastCount
            } catch (e: Throwable) {
                err = (e.message ?: e.javaClass.simpleName).take(40)
            }
        }

        val a11y = AimAccessibilityService.instance

        if (Config.afk && a11y != null) {
            if (now - lastAfkAt >= Config.afkInterval) {
                lastAfkAt = now
                afkTicks++
                if (afkTicks % 12 == 0) {
                    a11y.swipe(cx - 120, cy + 260, cx + 120, cy + 260)
                } else {
                    a11y.tap(cap.screenW * 0.82f, cap.screenH * 0.80f)
                }
            }
        } else if (a11y != null && Config.armed) {
            var best: RectF? = null
            var bestD = Config.fovRadius.toFloat()
            for (t in targets) {
                val dist = hypot(t.centerX() - cx, t.bottom - cy)
                if (dist < bestD) {
                    best = t
                    bestD = dist
                }
            }

            if (best == null) {
                a11y.end()
                aimX = cx
                aimY = cy
            } else if (!a11y.isHolding) {
                aimX = cx
                aimY = cy
                a11y.begin(cx, cy)
            } else {
                val dx = (best.centerX() - aimX).coerceIn(-Config.maxStep, Config.maxStep)
                val dy = (best.bottom - aimY).coerceIn(-Config.maxStep, Config.maxStep)
                if (hypot(dx, dy) >= Config.deadzone) {
                    aimX += dx * Config.smoothing
                    aimY += dy * Config.smoothing
                    a11y.moveTo(aimX, aimY)
                }
            }
        }

        val hud = buildString {
            append("FPS ").append(fps)
            append(" | OBJ ").append(targets.size)
            append(" | PX ").append(maskPx)
            append(if (Config.afk) " | AFK" else if (Config.armed) " | AIM" else " | OFF")
            if (a11y == null) append(" | SIN ACCESIBILIDAD")
            if (err.isNotEmpty()) append(" | ERR ").append(err)
        }

        overlay?.update(targets, Config.fovRadius, hud)
    }

    private fun buildNotification(): Notification {
        val stop = PendingIntent.getService(
            this, 0,
            Intent(this, AimService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "ffaim")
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
