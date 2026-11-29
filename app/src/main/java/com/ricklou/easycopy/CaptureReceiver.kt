package com.ricklou.easycopy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.content.ContextCompat

/**
 * 通知点击后的捕获入口：
 * 点击通知 → 等待 1 秒 → 用无障碍服务捕获当前屏幕文字 → 展示悬浮方块。
 */
class CaptureReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != OverlayService.ACTION_CAPTURE) return

        // 需求：点击通知 1 秒后捕获界面文字
        Handler(Looper.getMainLooper()).postDelayed({
            val acc = CopyAccessibilityService.instance
            if (acc == null) {
                Toast.makeText(context, "无障碍服务未开启，请先在系统设置中开启", Toast.LENGTH_SHORT).show()
                return@postDelayed
            }
            val blocks = acc.captureTextBlocks()
            if (blocks.isEmpty()) {
                Toast.makeText(context, "未检测到可复制的文字，请重试", Toast.LENGTH_SHORT).show()
                return@postDelayed
            }
            showOverlay(context, blocks)
        }, 1000)
    }

    private fun showOverlay(context: Context, blocks: List<TextBlock>) {
        val existing = OverlayService.instance
        if (existing != null) {
            existing.showBlocks(blocks)
            return
        }
        // 服务未运行时启动前台服务，稍后重试挂载方块
        ContextCompat.startForegroundService(context, Intent(context, OverlayService::class.java))
        val handler = Handler(Looper.getMainLooper())
        var attempts = 0
        val retry = object : Runnable {
            override fun run() {
                attempts++
                val svc = OverlayService.instance
                if (svc != null) {
                    svc.showBlocks(blocks)
                } else if (attempts < 15) {
                    handler.postDelayed(this, 200)
                } else {
                    Toast.makeText(context, "悬浮窗启动失败，请重新打开应用", Toast.LENGTH_SHORT).show()
                }
            }
        }
        handler.postDelayed(retry, 200)
    }
}
