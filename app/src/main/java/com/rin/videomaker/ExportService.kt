package com.rin.videomaker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log

/** State of the running export, observed by the screen. All callbacks arrive on the main thread. */
object ExportState {
    var project: Project? = null
    var settings = ExportSettings()
    var running = false
    var progress = 0f
    var frame: Bitmap? = null
    var result: Uri? = null
    var message = ""
    var exporter: Exporter? = null
    var listener: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    fun post(f: ExportState.() -> Unit) { main.post { f(); listener?.invoke() } }
}

class ExportService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(percent: Int): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "export")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Rin-video maker")
            .setContentText("Создаётся видео: $percent%")
            .setProgress(100, percent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("export", "Создание видео", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, notification(0), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        val project = ExportState.project
        if (project == null || ExportState.exporter != null) {
            if (ExportState.exporter == null) stopSelf()
            return START_NOT_STICKY
        }
        var last = -1
        val exporter = Exporter(applicationContext, project, ExportState.settings) { p, frame ->
            val percent = (p * 100).toInt()
            if (percent != last) { last = percent; manager.notify(1, notification(percent)) }
            ExportState.post { progress = p; if (frame != null) this.frame = frame }
        }
        Diag.init(this)
        ExportState.exporter = exporter
        val lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rin:export")
        lock.acquire(3 * 60 * 60 * 1000L)
        Thread {
            var uri: Uri? = null
            val text = try {
                val r = exporter.run()
                uri = r.uri
                r.description
            } catch (e: Exporter.Cancelled) {
                "Отменено"
            } catch (e: Throwable) {
                Log.e("RinVM", "export", e)
                Diag.log("export FAILED: " + Log.getStackTraceString(e))
                "Ошибка: ${e.message ?: e.javaClass.simpleName}"
            }
            if (lock.isHeld) lock.release()
            ExportState.post { running = false; result = uri; message = text; this.exporter = null }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }.start()
        return START_NOT_STICKY
    }
}
