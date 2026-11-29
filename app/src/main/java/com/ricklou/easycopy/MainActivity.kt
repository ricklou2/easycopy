package com.ricklou.easycopy

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * 打开应用即：
 * 1) 请求通知权限（Android 13+）
 * 2) 引导开启无障碍服务
 * 3) 引导开启悬浮窗权限
 * 4) 启动前台服务并创建常驻通知
 */
class MainActivity : AppCompatActivity() {

    private lateinit var statusAccessibility: TextView
    private lateinit var statusNotification: TextView
    private lateinit var statusOverlay: TextView

    private val notifPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            refreshStatus()
            // 授权结果返回后（无论授予与否）再启动前台服务：
            // 授予则通知正常显示；未授予则由系统隐藏通知，用户去设置补授后回到应用即恢复
            startCopyService()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        statusAccessibility = findViewById(R.id.status_accessibility)
        statusNotification = findViewById(R.id.status_notification)
        statusOverlay = findViewById(R.id.status_overlay)

        // 状态栏透明：绿色头部延伸进状态栏区域，消除顶部白条
        val root = findViewById<View>(R.id.root)
        val header = findViewById<View>(R.id.header)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            header.updatePadding(top = bars.top)
            v.updatePadding(left = bars.left, right = bars.right, bottom = bars.bottom)
            WindowInsetsCompat.CONSUMED
        }

        findViewById<Button>(R.id.btn_accessibility).setOnClickListener { openAccessibilitySettings() }
        findViewById<Button>(R.id.btn_notification).setOnClickListener { openNotificationSettings() }
        findViewById<Button>(R.id.btn_overlay).setOnClickListener { openOverlaySettings() }
        findViewById<Button>(R.id.btn_refresh).setOnClickListener { refreshStatus() }

        // 只要打开应用就刷新一次常驻通知（服务未运行则启动，已运行则重新发布通知）
        startCopyService()
        // 只要打开应用页面，就重新发送一次进行中通知
        refreshOngoingNotification()
        // 通知权限缺失时自动引导（首次弹系统权限框，仍不授予则下次直接进设置页）
        ensureNotificationVisible()
        refreshStatus()
        guidePermissionsOnce()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        // 每次回到应用页面（含从系统设置返回）都重新发送一次进行中通知，无需重启应用
        refreshOngoingNotification()
        startCopyService()
        ensureNotificationVisible()
    }

    // ---------- 权限引导 ----------

    /** 直接通过通知管理器重新发送一条进行中通知（与前台服务发布的同一条） */
    private fun refreshOngoingNotification() {
        try {
            OverlayService.ensureNotificationChannel(this)
            val notification = OverlayService.buildOngoingNotification(this)
            NotificationManagerCompat.from(this).notify(
                OverlayService.NOTIFICATION_ID,
                notification
            )
        } catch (_: Exception) {
        }
    }

    /** 上次跳转系统通知设置的时间，防止从设置页返回时反复跳转 */
    private var lastJumpToSettingsAt = 0L

    /**
     * 确保常驻通知能显示：
     * - 权限未授予：首次弹系统权限框；弹过仍未授予，则 Toast + 直达系统通知设置页
     * - 权限已授予但总开关/通知渠道被关闭：Toast + 直达系统通知设置页
     */
    private fun ensureNotificationVisible() {
        // 刚从设置页返回（用户可能正在设置），避免反复跳转
        if (System.currentTimeMillis() - lastJumpToSettingsAt < 3000) return

        if (!isNotificationAllowed()) {
            val prefs = getSharedPreferences("copier", MODE_PRIVATE)
            if (!prefs.getBoolean("notif_prompted", false)) {
                // 首次：弹系统权限框
                prefs.edit().putBoolean("notif_prompted", true).apply()
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                // 弹过仍没授予：直接进系统通知设置页，打开「通知」开关
                Toast.makeText(this, "通知权限未开启，请打开「通知」开关", Toast.LENGTH_LONG).show()
                openNotificationSettingsDirect()
                lastJumpToSettingsAt = System.currentTimeMillis()
            }
            return
        }
        // 权限已授予，但总开关或通知渠道被关闭
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled() ||
            isNotificationChannelDisabled()
        ) {
            Toast.makeText(this, "应用通知被关闭，请打开「通知」开关", Toast.LENGTH_LONG).show()
            openNotificationSettingsDirect()
            lastJumpToSettingsAt = System.currentTimeMillis()
        }
    }

    private fun isNotificationChannelDisabled(): Boolean {
        return try {
            val nm = getSystemService(NotificationManager::class.java)
            nm.getNotificationChannel(OverlayService.CHANNEL_ID)?.importance ==
                NotificationManager.IMPORTANCE_NONE
        } catch (_: Exception) {
            false
        }
    }

    private fun startCopyService() {
        try {
            ContextCompat.startForegroundService(this, Intent(this, OverlayService::class.java))
        } catch (_: Exception) {
        }
    }

    /** 首次打开自动按顺序引导开启无障碍 → 悬浮窗权限 */
    private fun guidePermissionsOnce() {
        val prefs = getSharedPreferences("copier", MODE_PRIVATE)
        val editor = prefs.edit()
        if (!isAccessibilityEnabled() && !prefs.getBoolean("prompted_acc", false)) {
            editor.putBoolean("prompted_acc", true).apply()
            openAccessibilitySettings()
        } else if (!Settings.canDrawOverlays(this) && !prefs.getBoolean("prompted_overlay", false)) {
            editor.putBoolean("prompted_overlay", true).apply()
            openOverlaySettings()
        }
    }

    // ---------- 跳转系统设置 ----------

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private fun openNotificationSettings() {
        if (Build.VERSION.SDK_INT >= 33 && !isNotificationAllowed()) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        // 已授予或系统低于 13，直接进入通知设置页
        openNotificationSettingsDirect()
    }

    private fun openNotificationSettingsDirect() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        startActivity(intent)
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    // ---------- 状态检查 ----------

    private fun refreshStatus() {
        setStatus(statusAccessibility, isAccessibilityEnabled())
        setStatus(statusNotification, isNotificationAllowed())
        setStatus(statusOverlay, Settings.canDrawOverlays(this))
    }

    private fun setStatus(view: TextView, enabled: Boolean) {
        view.text = getString(if (enabled) R.string.status_enabled else R.string.status_disabled)
        view.setTextColor(
            ContextCompat.getColor(
                this,
                if (enabled) R.color.status_ok else R.color.status_bad
            )
        )
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = ComponentName(this, CopyAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun isNotificationAllowed(): Boolean {
        if (Build.VERSION.SDK_INT >= 33) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            return granted
        }
        return true
    }
}
