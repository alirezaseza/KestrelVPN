package com.kestrel.vpn.vpn

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.kestrel.vpn.KestrelApp
import com.kestrel.vpn.R
import com.kestrel.vpn.ui.MainActivity

/**
 * Builds and posts the VPN foreground-service notification and the alert notifications.
 * Extracted from KestrelVpnService (no behaviour change) so the service only owns tunnel lifecycle.
 */
internal class VpnNotifications(private val context: Context) {

    fun buildStatus(title: String, text: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val disconnectIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, KestrelVpnService::class.java).apply {
                action = KestrelVpnService.ACTION_DISCONNECT
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, KestrelApp.CHANNEL_VPN_STATUS)
            .setSmallIcon(R.drawable.ic_tile_vpn)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent)
            .addAction(
                R.drawable.ic_tile_vpn,
                context.getString(R.string.vpn_action_disconnect),
                disconnectIntent
            )
            .build()
    }

    fun updateStatus(title: String, text: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID_STATUS, buildStatus(title, text))
    }

    fun postAlert(title: String, body: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val notification = NotificationCompat.Builder(context, KestrelApp.CHANNEL_VPN_ALERTS)
            .setSmallIcon(R.drawable.ic_tile_vpn)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIFICATION_ID_ALERT, notification)
    }

    companion object {
        const val NOTIFICATION_ID_STATUS = 1001
        const val NOTIFICATION_ID_ALERT = 1002
    }
}
