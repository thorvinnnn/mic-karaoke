package com.karaoke

import android.app.*
import android.content.Context
import android.content.Intent
import java.net.Inet4Address
import java.net.NetworkInterface

object Net {
    fun localIps(): List<String> {
        val out = mutableListOf<String>()
        try {
            for (ni in NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()) {
                if (!ni.isUp || ni.isLoopback) continue
                for (a in ni.inetAddresses) {
                    if (a is Inet4Address && !a.isLoopbackAddress) a.hostAddress?.let { out.add(it) }
                }
            }
        } catch (_: Exception) {}
        return out
    }
}

object Notif {
    private const val CH = "karaoke"

    private fun base(ctx: Context): Notification.Builder {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "Karaoke WiFi", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(ctx, 1,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_stat_mic)
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
    }

    private fun action(ctx: Context, cls: Class<*>, act: String, code: Int) =
        PendingIntent.getService(ctx, code, Intent(ctx, cls).setAction(act), PendingIntent.FLAG_IMMUTABLE)

    fun mic(ctx: Context): Notification = base(ctx)
        .setContentTitle("Mikrofon aktif")
        .setContentText("Mengirim suara ke HP Player")
        .addAction(android.R.drawable.ic_media_pause, "Berhenti", action(ctx, MicService::class.java, "STOP", 10))
        .build()

    fun player(ctx: Context): Notification {
        val muted = Engine.muted
        return base(ctx)
            .setContentTitle(if (muted) "Mic dibisukan" else "Player aktif")
            .setContentText(if (muted) "Suara mic tidak diputar" else "Menerima suara dari HP Mic")
            .addAction(android.R.drawable.ic_lock_silent_mode,
                if (muted) "Nyalakan mic" else "Bisukan mic",
                action(ctx, PlayerService::class.java, "MUTE", 20))
            .addAction(android.R.drawable.ic_media_pause, "Berhenti",
                action(ctx, PlayerService::class.java, "STOP", 21))
            .build()
    }
}
