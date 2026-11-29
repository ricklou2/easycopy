package com.ricklou.easycopy

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Toast

/**
 * 复制器无障碍服务：读取当前活动窗口中的可见文字及其屏幕坐标。
 * 文字仅在本机用于复制，不收集、不上传。
 */
class CopyAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: CopyAccessibilityService? = null

        // 一屏文字块通常只有几十个；999 相当于不设上限，同时防止极端页面卡顿
        private const val MAX_BLOCKS = 999

        // 最近一次捕获时所在应用的包名；用于检测「已离开复制场景」自动关闭悬浮窗
        @Volatile
        var lastCapturePackage: String? = null
    }

    private val handler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        // 请求过滤按键（返回键关闭悬浮窗）；Android 13+ 由系统自动授予，
        // 老版本系统不支持时会自动忽略，不影响其他功能
        serviceInfo = serviceInfo.apply {
            flags = flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 窗口变化事件作为快速触发：延迟后校验是否已离开被复制的应用
        val t = event?.eventType
        if (t == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            t == AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            handler.postDelayed({ checkAndCloseIfLeft() }, 400)
        }
    }

    override fun onInterrupt() {
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // 悬浮窗选择界面显示时：按返回键 = 关闭复制（关闭悬浮窗），不退出下层应用
        if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_DOWN) {
            val overlay = OverlayService.instance
            if (overlay != null && overlay.isOverlayShowing) {
                handler.post {
                    overlay.dismissOverlay()
                    Toast.makeText(applicationContext, "已关闭复制", Toast.LENGTH_SHORT).show()
                }
                return true
            }
        }
        return super.onKeyEvent(event)
    }

    // ---------- 离开即关闭（返回键 / 主页键 / 切换应用） ----------

    private var watchRunnable: Runnable? = null

    /** 由悬浮窗服务在展示方块后调用，开始周期监控（500ms 主动查询，不依赖系统事件派发） */
    fun startOverlayWatch() {
        stopOverlayWatch()
        val r = object : Runnable {
            override fun run() {
                val overlay = OverlayService.instance ?: return
                if (!overlay.isOverlayShowing) return
                checkAndCloseIfLeft()
                if (overlay.isOverlayShowing) handler.postDelayed(this, 500)
            }
        }
        watchRunnable = r
        handler.postDelayed(r, 500)
    }

    /** 由悬浮窗服务在关闭悬浮窗后调用，停止周期监控 */
    fun stopOverlayWatch() {
        watchRunnable?.let { handler.removeCallbacks(it) }
        watchRunnable = null
    }

    /**
     * 检测被复制的应用是否仍在前台可见：
     * 遍历系统窗口列表，若找不到「捕获时的应用窗口且仍可见」→ 已离开（返回退出/回桌面/切应用），关闭悬浮窗。
     * 用窗口列表而非 rootInActiveWindow：悬浮窗按钮窗口获取焦点时，rootInActiveWindow 会指向我们自己，
     * 导致误判；窗口列表 + 可见性不受焦点影响。
     */
    private fun checkAndCloseIfLeft() {
        val overlay = OverlayService.instance ?: return
        if (!overlay.isOverlayShowing) return
        val captured = lastCapturePackage ?: return
        val stillVisible = windows.any { w ->
            w.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                w.root?.packageName?.toString() == captured &&
                w.root?.isVisibleToUser == true
        }
        if (!stillVisible) {
            overlay.dismissOverlay()
            Toast.makeText(applicationContext, "已关闭复制", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    /** 捕获当前活动窗口中的所有文字块 */
    fun captureTextBlocks(): List<TextBlock> {
        val root = rootInActiveWindow ?: return emptyList()
        lastCapturePackage = root.packageName?.toString()
        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        val found = mutableListOf<TextBlock>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val text = node.text?.toString()?.trim().orEmpty()

            if (text.isNotEmpty()) {
                // 若该节点还有带文字的子节点，则跳过父节点（避免重复取到整块容器）
                var hasChildText = false
                var i = 0
                while (i < node.childCount) {
                    val child = node.getChild(i)
                    if (child?.text?.toString()?.trim().orEmpty().isNotEmpty()) {
                        hasChildText = true
                        break
                    }
                    i++
                }
                if (!hasChildText) {
                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    // 可见，或位置完全在屏幕内（兼容贴近底部导航栏被遮挡的文字）
                    if (rect.width() > 0 && rect.height() > 0 &&
                        (node.isVisibleToUser || isWithinScreen(rect, screenW, screenH))
                    ) {
                        found.add(TextBlock(text, rect))
                    }
                }
            }

            var i = 0
            while (i < node.childCount) {
                node.getChild(i)?.let { queue.addLast(it) }
                i++
            }
        }

        return dedupe(found).take(MAX_BLOCKS)
    }

    private fun isWithinScreen(r: Rect, w: Int, h: Int): Boolean =
        r.top >= 0 && r.left >= 0 && r.bottom <= h && r.right <= w

    /** 按 上→下、左→右 排序并去掉大面积重叠的重复块 */
    private fun dedupe(blocks: List<TextBlock>): List<TextBlock> {
        val sorted = blocks.sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))
        val accepted = mutableListOf<TextBlock>()
        for (b in sorted) {
            val heavyOverlap = accepted.any { a ->
                val inter = Rect()
                if (inter.setIntersect(a.bounds, b.bounds)) {
                    val minArea = minOf(
                        a.bounds.width() * a.bounds.height(),
                        b.bounds.width() * b.bounds.height()
                    )
                    minArea > 0 && inter.width() * inter.height() * 2 > minArea
                } else {
                    false
                }
            }
            if (!heavyOverlap) accepted.add(b)
        }
        return accepted
    }
}
