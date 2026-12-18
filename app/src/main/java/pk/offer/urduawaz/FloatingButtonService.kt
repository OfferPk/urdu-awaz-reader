package pk.offer.urduawaz

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Button
import kotlin.math.abs

/**
 * Small floating on/off button over other apps (e.g. over WhatsApp while
 * a report is being read). Tap toggles reading on/off — turning off stops
 * speech immediately. Drag to move it out of the way.
 * Only started from the main screen after the user grants overlay access.
 */
class FloatingButtonService : Service() {

    private var windowManager: WindowManager? = null
    private var button: Button? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (button == null) showButton()
        refreshLabel()
        return START_STICKY
    }

    private fun refreshLabel() {
        val on = Settings.isEnabled(this)
        button?.apply {
            text = if (on) "آواز: آن" else "آواز: بند"
            setBackgroundColor(if (on) Color.rgb(27, 94, 32) else Color.rgb(90, 90, 90))
            setTextColor(Color.WHITE)
        }
    }

    private fun showButton() {
        val wm = getSystemService(WindowManager::class.java) ?: return
        windowManager = wm
        val density = resources.displayMetrics.density
        val btn = Button(this).apply {
            textSize = 17f
            minHeight = (56 * density).toInt()
            minWidth = (110 * density).toInt()
            setPadding((20 * density).toInt(), (14 * density).toInt(),
                (20 * density).toInt(), (14 * density).toInt())
        }
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 240
        }

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        btn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = params.x; startY = params.y
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (abs(dx) > 12 || abs(dy) > 12) dragged = true
                    if (dragged) {
                        params.x = startX + dx.toInt()
                        params.y = startY + dy.toInt()
                        try {
                            wm.updateViewLayout(btn, params)
                        } catch (_: Exception) {
                            // Window gone; nothing to update.
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        val nowEnabled = !Settings.isEnabled(this)
                        Settings.setEnabled(this, nowEnabled)
                        refreshLabel()
                    }
                    true
                }
                else -> false
            }
        }

        try {
            wm.addView(btn, params)
            button = btn
        } catch (_: Exception) {
            // Overlay permission missing or revoked: stop quietly.
            stopSelf()
        }
    }

    override fun onDestroy() {
        button?.let {
            try {
                windowManager?.removeView(it)
            } catch (_: Exception) {
                // Already removed.
            }
        }
        button = null
        super.onDestroy()
    }
}
