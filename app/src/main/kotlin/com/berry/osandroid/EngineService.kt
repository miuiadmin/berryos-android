package com.berry.osandroid

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import java.util.Locale

/**
 * Foreground service that keeps the BerryOS QEMU process alive while the user is in other
 * apps and holds a partial wake lock so the guest keeps running with the screen off.
 *
 * The notification action "Stop all" calls [BerryEngine.stopAll]; when the last container
 * exits, [BerryEngine] stops this service and the wake lock is released.
 */
class EngineService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL, "BerryOS Engine", NotificationManager.IMPORTANCE_LOW)
            ch.description = "BerryOS virtual engine status"
            nm.createNotificationChannel(ch)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ALL) {
            val app = application as BerryApplication
            app.engine.stopAll()
            app.downloads.cancelAll()
            stopSelf()
            return START_NOT_STICKY
        }
        val notif = buildNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "berryos:engine").apply {
                setReferenceCounted(false)
                acquire(24 * 60 * 60 * 1000L)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { wakeLock?.release() }
        wakeLock = null
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun isZh(ctx: Context): Boolean {
        val code = ctx.getSharedPreferences("berryos", Context.MODE_PRIVATE).getString("lang", null)
        return when (code) {
            "zh" -> true
            "en" -> false
            else -> true
        }
    }

    companion object {
        const val CHANNEL = "berryos-engine"
        const val NOTIF_ID = 1001
        const val ACTION_START = "com.berry.osandroid.action.ENGINE_START"
        const val ACTION_STOP_ALL = "com.berry.osandroid.action.ENGINE_STOP_ALL"

        fun start(ctx: Context) {
            val i = Intent(ctx, EngineService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, EngineService::class.java)) }
        }

        /** Stops the service only when neither containers nor downloads are active. */
        fun stopIfIdle(ctx: Context) {
            val app = ctx.applicationContext as? BerryApplication ?: return
            if (!app.engine.hasActiveWork() && !app.downloads.hasActive()) stop(ctx)
        }

        /** Refreshes the foreground notification (progress updates are throttled by callers). */
        fun notifyUpdate(ctx: Context) {
            runCatching {
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.notify(NOTIF_ID, buildNotification(ctx))
            }
        }

        private fun isZh(ctx: Context): Boolean {
            val code = ctx.getSharedPreferences("berryos", Context.MODE_PRIVATE).getString("lang", null)
            return when (code) {
                "zh" -> true
                "en" -> false
                else -> true
            }
        }

        private fun fmtBytes(bytes: Long): String {
            val mb = bytes / 1048576.0
            return if (mb >= 1.0) String.format(Locale.US, "%.1f MiB", mb) else String.format(Locale.US, "%.0f KiB", bytes / 1024.0)
        }

        private fun downloadLine(ctx: Context, zh: Boolean): Pair<String, String>? {
            val app = ctx.applicationContext as? BerryApplication ?: return null
            val active = app.downloads.states.value.values.filter { it.active }
            if (active.isEmpty()) return null
            val first = active.first()
            val name = first.image.fileName
            val detail = when (first.stage) {
                com.berry.osandroid.data.DownloadStage.DOWNLOADING -> {
                    val total = if (first.total > 0) fmtBytes(first.total) else "?"
                    val speed = if (first.speedBps > 0) " · " + fmtBytes(first.speedBps) + "/s" else ""
                    "${(first.fraction * 100).toInt()}% · ${fmtBytes(first.bytes)} / $total$speed"
                }
                com.berry.osandroid.data.DownloadStage.VERIFYING ->
                    (if (zh) "校验镜像 " else "verifying ") + "${(first.verifyProgress * 100).toInt()}%"
                else -> ""
            }
            val more = if (active.size > 1) (if (zh) " 等 ${active.size} 个" else " +${active.size - 1} more") else ""
            val title = if (zh) "正在下载镜像$more" else "Downloading image$more"
            return title to "$name · $detail"
        }

        private fun buildNotification(ctx: Context): Notification {
            val zh = isZh(ctx)
            val dl = downloadLine(ctx, zh)
            val open = PendingIntent.getActivity(
                ctx,
                0,
                Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val stop = PendingIntent.getService(
                ctx,
                1,
                Intent(ctx, EngineService::class.java).setAction(ACTION_STOP_ALL),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(ctx, CHANNEL)
            } else {
                Notification.Builder(ctx)
            }
            val title: String
            val text: String
            if (dl != null) {
                title = dl.first
                text = dl.second
            } else {
                title = if (zh) "BerryOS 运行中" else "BerryOS is running"
                text = if (zh) "虚拟引擎正在运行 · 点按返回应用" else "Virtual engine is running · tap to return"
            }
            return builder
                .setSmallIcon(R.drawable.ic_stat_berry)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(if (dl != null) 100 else 0, if (dl != null) 0 else 0, dl != null)
                .addAction(Notification.Action.Builder(null, if (zh) "全部停止" else "Stop all", stop).build())
                .build()
        }
    }
}
