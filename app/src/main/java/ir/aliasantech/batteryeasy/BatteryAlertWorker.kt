package ir.aliasantech.batteryeasy

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Worker
import androidx.work.WorkerParameters

class BatteryAlertWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {
    override fun doWork(): Result {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val intent = applicationContext.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return Result.retry()
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val percent = if (level >= 0) level * 100 / scale else -1
        val tempRaw = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
        val tempC = if (tempRaw >= 0) tempRaw / 10f else null
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val charging = plugged != 0 && (status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL)

        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureChannels(manager)

        updateAlert(prefs, manager, KEY_TEMP, ID_TEMP, tempC != null && tempC >= 45f,
            "هشدار دمای باتری",
            "دمای باتری حدود " + (tempC?.toInt()?.toString() ?: "نامشخص") + " درجه است. شارژ را متوقف کن، استفاده سنگین را کنار بگذار و اجازه بده گوشی در محیطی خنک و ایمن به‌تدریج خنک شود.")
        updateAlert(prefs, manager, KEY_LOW, ID_LOW, percent in 0..20 && !charging,
            "یادآوری شارژ باتری",
            "شارژ باتری به " + percent + "٪ رسیده است. اگر امکانش را داری، گوشی را به شارژر استاندارد و سازگار متصل کن.")
        updateAlert(prefs, manager, KEY_HIGH, ID_HIGH, percent >= 80 && charging,
            "پیشنهاد پایان شارژ",
            "شارژ باتری به " + percent + "٪ رسیده است. اگر برای امروز به شارژ کامل نیاز نداری، می‌توانی شارژر را جدا کنی.")
        return Result.success()
    }

    private fun updateAlert(
        prefs: android.content.SharedPreferences,
        manager: NotificationManager,
        key: String,
        id: Int,
        active: Boolean,
        title: String,
        message: String
    ) {
        val wasActive = prefs.getBoolean(key, false)
        if (active && !wasActive) {
            val openApp = PendingIntent.getActivity(
                applicationContext, id, Intent(applicationContext, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(if (id == ID_TEMP) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(openApp)
                .build()
            manager.notify(id, notification)
        }
        prefs.edit().putBoolean(key, active).apply()
    }

    private fun ensureChannels(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "هشدارهای باتری آسان", NotificationManager.IMPORTANCE_DEFAULT)
            channel.description = "یادآوری شارژ و هشدار دمای باتری"
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val PREFS = "battery_alert_state"
        const val CHANNEL_ID = "battery_health_alerts"
        const val KEY_TEMP = "temperature_alert_active"
        const val KEY_LOW = "low_charge_alert_active"
        const val KEY_HIGH = "high_charge_alert_active"
        const val ID_TEMP = 101
        const val ID_LOW = 102
        const val ID_HIGH = 103
    }
}
