package com.ricklou.easycopy

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * 悬浮窗前台服务：
 * - 负责常驻通知（点击后由 CaptureReceiver 触发捕获，通知不消失）
 * - 负责展示/关闭由方块组成的悬浮窗（每个方块对应一块文字区域）
 * - 点击方块即复制对应文字并 Toast「复制成功」，悬浮窗不自动退出
 *
 * 每个方块是独立的小窗口，直接用无障碍返回的屏幕绝对坐标（x=r.left, y=r.top）
 * + FLAG_LAYOUT_IN_SCREEN，避免状态栏高度导致的整体偏移；
 * FLAG_NOT_TOUCH_MODAL 让方块之外的区域手势穿透到下层应用。
 */
class OverlayService : Service() {

    companion object {
        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "copier_service"
        const val ACTION_CAPTURE = "com.ricklou.easycopy.action.CAPTURE"

        // 一屏文字块通常只有几十个；999 相当于不设上限，同时防止极端页面卡顿
        private const val MAX_SQUARES = 999

        @Volatile
        var instance: OverlayService? = null

        /** 确保通知渠道存在（MainActivity 直接重发通知前也要先建渠道，否则不显示） */
        @JvmStatic
        fun ensureNotificationChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            )
            channel.description = context.getString(R.string.notification_text)
            channel.setShowBadge(false)
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }

        /** 构造进行中（常驻）通知，供服务发布与 MainActivity 重发共用 */
        @JvmStatic
        fun buildOngoingNotification(context: Context): Notification {
            val captureIntent = Intent(context, CaptureReceiver::class.java).setAction(ACTION_CAPTURE)
            val pending = PendingIntent.getBroadcast(
                context,
                0,
                captureIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_copy)
                .setContentTitle(context.getString(R.string.notification_title))
                .setContentText(context.getString(R.string.notification_text))
                .setContentIntent(pending)
                .setOngoing(true)
                .setAutoCancel(false)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .build()
        }
    }

    private lateinit var windowManager: WindowManager
    private val squareViews = mutableListOf<View>()
    private var headerView: View? = null
    private val handler = Handler(Looper.getMainLooper())
    private val density by lazy { resources.displayMetrics.density }

    /** 悬浮窗是否正在显示（供无障碍服务判断返回键是否应拦截） */
    @Volatile
    var isOverlayShowing = false

    override fun onCreate() {
        super.onCreate()
        instance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        val notification = buildNotification()
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // 每次启动/重新拉起都重新发布前台通知：
        // 覆盖「先启动后补授通知权限」的场景——应用回到前台重新拉起服务即可补显通知，无需重启
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } catch (e: Exception) {
            // 发布失败不能静默：Toast 提示原因
            Toast.makeText(this, "通知发布失败：" + e.message, Toast.LENGTH_LONG).show()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        dismissOverlay()
        if (instance === this) instance = null
        super.onDestroy()
    }

    // ---------- 常驻通知 ----------

    private fun createNotificationChannel() {
        ensureNotificationChannel(this)
    }

    private fun buildNotification(): Notification {
        return buildOngoingNotification(this)
    }

    // ---------- 悬浮方块 ----------

    /** 展示悬浮方块；重复调用会先清掉旧方块再展示新的 */
    fun showBlocks(blocks: List<TextBlock>) {
        dismissOverlay()
        if (blocks.isEmpty()) {
            Toast.makeText(this, "未检测到可复制的文字", Toast.LENGTH_SHORT).show()
            return
        }

        val screenW = resources.displayMetrics.widthPixels
        val screenH = resources.displayMetrics.heightPixels
        var shown = 0

        for (block in blocks) {
            if (shown >= MAX_SQUARES) break
            val r = block.bounds
            // 跳过明显越界的块
            if (r.left < -20 || r.top < -20 || r.right > screenW + 20 || r.bottom > screenH + 20) continue

            // 方块直接盖住对应文字区域（50% 透明度）。
            // 每个方块是独立窗口：坐标直接用无障碍返回的屏幕绝对坐标（r.left/r.top），
            // 配合 FLAG_LAYOUT_IN_SCREEN，窗口内容从屏幕(0,0)起算，避免状态栏偏移
            val view = createSquare(block)
            val params = WindowManager.LayoutParams(
                r.width(),
                r.height(),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = r.left
                y = r.top
            }
            try {
                windowManager.addView(view, params)
                squareViews.add(view)
                shown++
            } catch (_: Exception) {
                // 单个方块添加失败不影响其余方块
            }
        }

        if (shown == 0) {
            Toast.makeText(this, "未检测到可复制的文字", Toast.LENGTH_SHORT).show()
            return
        }
        addHeader()
        isOverlayShowing = true
        // 启动「离开即关闭」监控：返回键退出 / 主页键回桌面 / 切到其他应用时自动关闭
        CopyAccessibilityService.instance?.startOverlayWatch()
    }

    private fun createSquare(block: TextBlock): View {
        val view = FrameLayout(this)
        view.background = ContextCompat.getDrawable(this, R.drawable.square_bg)
        view.isClickable = true
        view.isFocusable = true
        view.setOnClickListener {
            copyText(block.text)
            flashSquare(view)
        }
        return view
    }

    private fun copyText(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("复制器", text))
        Toast.makeText(this, "复制成功", Toast.LENGTH_SHORT).show()
    }

    private fun flashSquare(view: View) {
        view.alpha = 1f
        view.animate().alpha(0.4f).setDuration(120).withEndAction {
            view.animate().alpha(1f).setDuration(200).start()
        }.start()
    }

    /** 右上角悬浮按钮：仅 × 关闭按钮（不显示块数） */
    private fun addHeader() {
        val close = TextView(this)
        close.text = "×"
        close.setTextColor(Color.WHITE)
        close.textSize = 22f
        close.gravity = Gravity.CENTER
        close.background = ContextCompat.getDrawable(this, R.drawable.header_bg)
        close.isClickable = true
        close.isFocusable = true
        close.elevation = 4 * density
        close.setOnClickListener { dismissOverlay() }
        // 焦点窗口直接拦截物理返回键：不依赖无障碍服务，按返回键即关闭悬浮窗
        close.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_DOWN) {
                dismissOverlay()
                Toast.makeText(this, "已关闭复制", Toast.LENGTH_SHORT).show()
                true
            } else {
                false
            }
        }

        val screenW = resources.displayMetrics.widthPixels
        val size = (48 * density).toInt()
        val margin = (12 * density).toInt()
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // 注意：此窗口不设 FLAG_NOT_FOCUSABLE，才能获得焦点并收到返回键；
            // FLAG_NOT_TOUCH_MODAL 保证窗口外的手势仍穿透到下层应用
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenW - size - margin
            y = margin
        }
        windowManager.addView(close, params)
        headerView = close
    }

    /** 关闭悬浮窗（服务与常驻通知继续保留，等待下一次复制） */
    fun dismissOverlay() {
        squareViews.forEach { view ->
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
            }
        }
        squareViews.clear()
        headerView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        headerView = null
        handler.removeCallbacksAndMessages(null)
        isOverlayShowing = false
        CopyAccessibilityService.instance?.stopOverlayWatch()
    }
}
