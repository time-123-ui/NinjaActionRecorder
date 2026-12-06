package com.ninja.recorder

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max

class RecorderService : AccessibilityService() {
    private lateinit var wm: WindowManager
    private var touchLayer: View? = null
    private var recording = false
    private var playing = false
    private val handler = Handler(Looper.getMainLooper())
    private val points = mutableListOf<Pair<Float,Float>>()
    private var downAt = 0L
    private var startX = 0f
    private var startY = 0f
    private val prefs by lazy { getSharedPreferences("recorder", MODE_PRIVATE) }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when(intent?.action) {
                "com.ninja.recorder.START_RECORD" -> startRecording()
                "com.ninja.recorder.STOP_RECORD" -> stopRecording()
                "com.ninja.recorder.PLAY" -> play()
                "com.ninja.recorder.STOP_PLAY" -> { playing = false; handler.removeCallbacksAndMessages(null) }
            }
        }
    }
    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val f = IntentFilter().apply {
            addAction("com.ninja.recorder.START_RECORD"); addAction("com.ninja.recorder.STOP_RECORD")
            addAction("com.ninja.recorder.PLAY"); addAction("com.ninja.recorder.STOP_PLAY")
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, f, RECEIVER_NOT_EXPORTED) else @Suppress("DEPRECATION") registerReceiver(receiver, f)
    }
    private fun startRecording() {
        recording = true
        points.clear()
        showTouchLayer()
    }
    private fun stopRecording() { recording = false; removeTouchLayer() }
    private fun showTouchLayer() {
        if (touchLayer != null) return
        val v = object : View(this) {
            override fun onTouchEvent(e: MotionEvent): Boolean {
                when(e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { downAt=System.currentTimeMillis(); startX=e.rawX; startY=e.rawY; points.clear(); points.add(startX to startY) }
                    MotionEvent.ACTION_MOVE -> { points.add(e.rawX to e.rawY) }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        points.add(e.rawX to e.rawY)
                        val duration = max(80L, System.currentTimeMillis()-downAt)
                        val data = JSONObject().put("x", startX).put("y", startY).put("duration", duration)
                        val arr = JSONArray()
                        points.forEach { arr.put(JSONObject().put("x",it.first).put("y",it.second)) }
                        data.put("points",arr)
                        val all = try { JSONArray(prefs.getString("steps","[]")) } catch (_:Exception) { JSONArray() }
                        all.put(data); prefs.edit().putString("steps",all.toString()).apply()
                        forwardGesture(points.toList(), duration)
                    }
                }
                return true
            }
        }
        touchLayer = v
        val params = WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START }
        wm.addView(v, params)
    }
    private fun removeTouchLayer() { touchLayer?.let { try { wm.removeView(it) } catch (_:Exception) {} }; touchLayer=null }
    private fun forwardGesture(p: List<Pair<Float,Float>>, duration: Long) {
        if (p.isEmpty()) return
        val path = Path().apply { moveTo(p.first().first,p.first().second); p.drop(1).forEach { lineTo(it.first,it.second) } }
        val stroke = GestureDescription.StrokeDescription(path,0,duration)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(),null,null)
    }
    private fun play() {
        if (recording) stopRecording()
        val steps = try { JSONArray(prefs.getString("steps","[]")) } catch (_:Exception) { JSONArray() }
        if (steps.length()==0) return
        playing=true
        fun runAt(i:Int) {
            if (!playing || i>=steps.length()) { playing=false; return }
            val s=steps.getJSONObject(i); val arr=s.getJSONArray("points")
            val p=(0 until arr.length()).map { val o=arr.getJSONObject(it); o.getDouble("x").toFloat() to o.getDouble("y").toFloat() }
            forwardGesture(p,s.optLong("duration",150))
            handler.postDelayed({ runAt(i+1) }, s.optLong("duration",150)+120)
        }
        runAt(0)
    }
    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) {}
    override fun onInterrupt() { recording=false; playing=false; removeTouchLayer() }
    override fun onDestroy() { try { unregisterReceiver(receiver) } catch (_:Exception) {}; removeTouchLayer(); super.onDestroy() }
}