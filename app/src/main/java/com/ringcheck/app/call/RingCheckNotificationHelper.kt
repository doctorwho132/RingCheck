package com.ringcheck.app.call

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ringcheck.app.MainActivity
import com.ringcheck.app.domain.LookupResult
import com.ringcheck.app.domain.RiskLevel

class RingCheckNotificationHelper(private val context: Context) {

    init {
        ensureChannel()
    }

    private fun ensureChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "來電辨識即時通知",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "當未授權懸浮視窗權限時，於來電響鈴期間顯示辨識結果通知"
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showFallbackAlert(result: LookupResult) {
        if (!hasNotificationPermission()) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val riskPrefix = when (result.riskLevel) {
            RiskLevel.HIGH -> "🚨 高風險"
            RiskLevel.MEDIUM -> "📢 推銷提醒"
            RiskLevel.CAUTION -> "⚠️ 異常留意"
            RiskLevel.SAFE -> "✅ 可信來源"
            RiskLevel.UNKNOWN -> "📞 陌生來電"
        }

        val title = "$riskPrefix｜${result.label}"
        val content = buildString {
            append(result.displayNumber)
            if (result.regionInfo.isNotBlank()) {
                append("・").append(result.regionInfo)
            }
            if (result.detailNote.isNotBlank()) {
                append("\n").append(result.detailNote)
            }
            if (result.isOnlineChecking) {
                append("\n正在查詢外部 API…")
            }
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }

    fun cancelFallbackAlert() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    companion object {
        const val CHANNEL_ID = "ringcheck_incoming_alert"
        const val NOTIFICATION_ID = 16501
    }
}
