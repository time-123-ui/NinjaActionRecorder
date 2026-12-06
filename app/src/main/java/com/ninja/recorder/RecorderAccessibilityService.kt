package com.ninja.recorder

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CopyOnWriteArrayList

class RecorderAccessibilityService : AccessibilityService() {
    data class Step(val x: Float, val y: Float, val delay: Long)
    private val steps = CopyOnWriteArrayList<Step>()
    private val handler = Handler(Looper.getMainLooper())
    private var recording = false
    private var playing = false
    private var lastEventAt = 0L
    private var loopCount = 1
    private var loopIndex = 0
    private var stepIndex = 0
    private var overlay: LinearLayout? = null
    private var status: TextView? = null
    private lateinit var wm: WindowManager

    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        showOverlay()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!recording || event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_CLICKED &&
            event.eventType != AccessibilityEvent.TYPE_VIEW_LONG_CLICKED) return
        val node = event.source ?: return
        val rect = Rect()
        node.getBoundsInScreen(rect)
        node.recycle()
        if (rect.isEmpty) return
        val now = System.currentTimeMillis()
        val delay = if (lastEventAt == 0L) 0L else (now - lastEventAt).coerceIn(0L, 60000L)
        lastEventAt = now
        steps.add(Step(rect.exactCenterX(), rect.exactCenterY(), delay))
        updateStatus("录制中：${steps.size} 步")
    }

    override fun onInterrupt() { stopPlayback() }

    private fun showOverlay() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 8, 10, 8)
            setBackgroundColor(0xEE202124.toInt())
        }
        status = TextView(this).apply { text = "动作录制器 · 待机"; setTextColor(0xFFFFFFFF.toInt()) }
        panel.addView(status)
        fun button(label: String, action: () -> Unit) {
            panel.addView(Button(this).apply { text = label; setOnClickListener { action() } })
        }
        button("开始录制") {
            stopPlayback(); steps.clear(); lastEventAt = 0L; recording = true
            updateStatus("录制中：0 步")
        }
        button("停止录制") {
            recording = false; saveSteps(); updateStatus("已保存：${steps.size} 步")
        }
        button("回放一次") {
            recording = false; loopCount = 1; startPlayback()
        }
        button("循环 10 次") {
            recording = false; loopCount = 10; startPlayback()
        }
        button("暂停 / 停止") { recording = false; stopPlayback(); updateStatus("已停止") }
        overlay = panel
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 12; y = 180 }
        wm.addView(panel, params)
    }

    private fun saveSteps() {
        val array = JSONArray()
        steps.forEach { s -> array.put(JSONObject().put("x", s.x).put("y", s.y).put("delay", s.delay)) }
        getSharedPreferences("macro", MODE_PRIVATE).edit().putString("steps", array.toString()).apply()
    }

    private fun startPlayback() {
        if (playing) return
        if (steps.isEmpty()) { updateStatus("没有可回放的步骤"); return }
        playing = true; loopIndex = 0; stepIndex = 0
        playNext()
    }

    private fun playNext() {
        if (!playing) return
        if (stepIndex >= steps.size) {
            loopIndex++
            if (loopIndex >= loopCount) { stopPlayback(); updateStatus("回放完成"); return }
            stepIndex = 0
        }
        val step = steps[stepIndex]
        handler.postDelayed({
            if (!playing) return@postDelayed
            val path = Path().apply { moveTo(step.x, step.y) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 90))
                .build()
            dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    stepIndex++; playNext()
                }
                override fun onCancelled(gestureDescription: GestureDescription?) {
                    stopPlayback(); updateStatus("手势被系统取消")
                }
            }, handler)
            updateStatus("回放：第 ${stepIndex + 1}/${steps.size} 步")
        }, step.delay)
    }

    private fun stopPlayback() {
        playing = false
        handler.removeCallbacksAndMessages(null)
    }

    private fun updateStatus(text: String) { status?.text = text }

    override fun onDestroy() {
        stopPlayback()
        overlay?.let { runCatching { wm.removeView(it) } }
        overlay = null
        super.onDestroy()
    }
}
