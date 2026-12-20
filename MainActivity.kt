package com.beeswarm.mobile

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.PixelFormat
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 36, 28, 24)
        }
        root.addView(TextView(this).apply {
            text = "Bee Swarm Mobile"
            textSize = 26f
        })
        root.addView(TextView(this).apply {
            text = "Prototype 0.1 • Gesture-based controls"
            textSize = 14f
        })
        root.addView(Button(this).apply {
            text = "1. Enable Accessibility"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        })
        root.addView(Button(this).apply {
            text = "2. Allow floating panel"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    ))
                } else {
                    startService(Intent(this@MainActivity, FloatingPanelService::class.java))
                    Toast.makeText(this@MainActivity, "Floating panel started", Toast.LENGTH_SHORT).show()
                }
            }
        })
        root.addView(TextView(this).apply {
            text = "How to test: enable the accessibility service, allow overlay permission, open Roblox, then use the floating panel. Keep the game visible and stop the macro before switching apps."
            textSize = 15f
            setPadding(0, 18, 0, 0)
        })
        setContentView(root)
    }
}

class FloatingPanelService : android.app.Service() {
    private lateinit var windowManager: WindowManager
    private var panel: android.view.View? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (panel == null && Settings.canDrawOverlays(this)) showPanel()
        return START_NOT_STICKY
    }

    private fun showPanel() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 12, 14, 12)
            setBackgroundColor(0xEE20252B.toInt())
        }
        layout.addView(TextView(this).apply {
            text = "BEE SWARM"
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 16f
        })
        val status = TextView(this).apply {
            text = "Stopped"
            setTextColor(0xFFFFFFFF.toInt())
        }
        layout.addView(status)
        layout.addView(Button(this).apply {
            text = "Start Zigzag"
            setOnClickListener {
                val service = MacroAccessibilityService.instance
                if (service == null) status.text = "Enable accessibility first"
                else {
                    service.startPattern("zigzag")
                    status.text = "Running • Zigzag"
                }
            }
        })
        layout.addView(Button(this).apply {
            text = "Start Circle"
            setOnClickListener {
                val service = MacroAccessibilityService.instance
                if (service == null) status.text = "Enable accessibility first"
                else {
                    service.startPattern("circle")
                    status.text = "Running • Circle"
                }
            }
        })
        layout.addView(Button(this).apply {
            text = "STOP"
            setOnClickListener {
                MacroAccessibilityService.instance?.stopPattern()
                status.text = "Stopped"
            }
        })
        layout.addView(Button(this).apply {
            text = "Close panel"
            setOnClickListener { stopSelf() }
        })

        panel = layout
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (android.os.Build.VERSION.SDK_INT >= 26)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 18
            y = 120
        }
        windowManager.addView(layout, params)
    }

    override fun onDestroy() {
        panel?.let { try { windowManager.removeView(it) } catch (_: Exception) {} }
        panel = null
        MacroAccessibilityService.instance?.stopPattern()
        super.onDestroy()
    }
}

class MacroAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile var instance: MacroAccessibilityService? = null
            private set
    }

    @Volatile private var running = false
    private var worker: Thread? = null

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() { stopPattern() }

    fun startPattern(pattern: String) {
        stopPattern()
        running = true
        worker = Thread {
            var step = 0
            while (running) {
                val display = resources.displayMetrics
                val w = display.widthPixels.toFloat()
                val h = display.heightPixels.toFloat()
                val cx = w * 0.5f
                val cy = h * 0.70f
                val radius = (w * 0.16f).coerceAtLeast(55f)
                val points = if (pattern == "circle") {
                    val a = step * (Math.PI / 4.0)
                    listOf(
                        Pair(cx + radius * kotlin.math.cos(a).toFloat(), cy + radius * kotlin.math.sin(a).toFloat()),
                        Pair(cx + radius * kotlin.math.cos(a + Math.PI / 4).toFloat(), cy + radius * kotlin.math.sin(a + Math.PI / 4).toFloat())
                    )
                } else {
                    val x = if (step % 2 == 0) cx - radius else cx + radius
                    listOf(Pair(x, cy - radius * 0.45f), Pair(w - x, cy + radius * 0.45f))
                }
                points.forEach { p ->
                    if (!running) return@Thread
                    val path = Path().apply {
                        moveTo(cx, cy)
                        lineTo(p.first.coerceIn(8f, w - 8f), p.second.coerceIn(8f, h - 8f))
                    }
                    val gesture = GestureDescription.Builder()
                        .addStroke(GestureDescription.StrokeDescription(path, 0, 260))
                        .build()
                    dispatchGesture(gesture, null, null)
                    try { Thread.sleep(300) } catch (_: InterruptedException) { return@Thread }
                }
                step++
            }
        }.apply { name = "BeeSwarmMacro"; start() }
    }

    fun stopPattern() {
        running = false
        worker?.interrupt()
        worker = null
    }

    override fun onDestroy() {
        stopPattern()
        instance = null
        super.onDestroy()
    }
}
