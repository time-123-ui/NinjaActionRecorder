package com.ninja.recorder

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.content.ComponentName
import android.text.TextUtils
import android.view.accessibility.AccessibilityManager

class MainActivity : Activity() {
    private lateinit var status: TextView
    private fun serviceEnabled(): Boolean {
        val am = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabled = am.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        return enabled.any { it.resolveInfo.serviceInfo.packageName == packageName && it.resolveInfo.serviceInfo.name.endsWith("RecorderService") }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 32, 24, 24); gravity = Gravity.TOP }
        root.addView(TextView(this).apply { text = "忍者动作录制器"; textSize = 26f })
        root.addView(TextView(this).apply { text = "录制时会出现透明触摸层。你的点击和滑动会被转发到游戏，并保存为动作。"; textSize = 15f; setPadding(0,16,0,16) })
        status = TextView(this).apply { textSize = 15f; setPadding(0,12,0,16) }
        root.addView(status)
        fun button(label: String, action: () -> Unit) {
            root.addView(Button(this).apply { text = label; setOnClickListener { action() } }, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        button("开启无障碍服务") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        button("开始录制") { send("START_RECORD") }
        button("结束录制") { send("STOP_RECORD") }
        button("回放一次") { send("PLAY") }
        button("停止回放") { send("STOP_PLAY") }
        button("清空录制") { getSharedPreferences("recorder", MODE_PRIVATE).edit().remove("steps").apply(); refresh() }
        setContentView(root)
        refresh()
    }
    private fun send(action: String) {
        if (!serviceEnabled()) {
            Toast.makeText(this, "请先开启本应用的无障碍服务", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); return
        }
        sendBroadcast(Intent("com.ninja.recorder.$action").setPackage(packageName))
        Toast.makeText(this, "已发送：$action", Toast.LENGTH_SHORT).show()
        refresh()
    }
    private fun refresh() {
        val p = getSharedPreferences("recorder", MODE_PRIVATE)
        val n = try { org.json.JSONArray(p.getString("steps","[]")).length() } catch (_: Exception) { 0 }
        status.text = "无障碍服务：" + if (serviceEnabled()) "已开启" else "未开启" + "\n已录制动作：$n"
        if (n > 0) status.text = "无障碍服务：" + if (serviceEnabled()) "已开启" else "未开启" + "\n已录制动作：$n"
    }
    override fun onResume() { super.onResume(); if (::status.isInitialized) refresh() }
}