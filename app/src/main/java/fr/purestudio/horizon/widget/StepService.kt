package fr.purestudio.horizon.widget

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import fr.purestudio.horizon.R
import fr.purestudio.horizon.data.Repository
import fr.purestudio.horizon.data.Settings
import fr.purestudio.horizon.data.SettingsStore
import fr.purestudio.horizon.ui.MainActivity
import java.text.NumberFormat
import java.util.Locale

/** Podometre en temps reel : ecoute le capteur en continu et met a jour le compteur du widget a chaque pas. */
class StepService : Service(), SensorEventListener {

    private var lastPush = 0L
    private var lastNotified = -1000

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        try {
            val n = notification(Repository.stepsToday(this) ?: 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
            } else {
                startForeground(ID, n)
            }
            val sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
            val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
            if (sensor == null || !Repository.hasStepPermission(this)) {
                stopSelf()
                return
            }
            sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI, 0)
            sm.flush(this)
        } catch (t: Throwable) {
            android.util.Log.w("Horizon", "Podometre temps reel indisponible", t)
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        running = false
        try {
            (getSystemService(Context.SENSOR_SERVICE) as SensorManager).unregisterListener(this)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onSensorChanged(event: SensorEvent) {
        val counter = event.values.firstOrNull()?.toLong() ?: return
        val steps = Repository.applyCounter(this, counter)
        val now = System.currentTimeMillis()
        if (now - lastPush >= 250) {
            lastPush = now
            pushSteps(this, steps)
        }
        if (kotlin.math.abs(steps - lastNotified) >= 20) {
            lastNotified = steps
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(ID, notification(steps))
        }
    }

    private fun notification(steps: Int): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Podomètre en temps réel", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) }
            )
        }
        val pi = PendingIntent.getActivity(
            this, ID, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_s_steps)
            .setContentTitle("${NumberFormat.getIntegerInstance(Locale.FRANCE).format(steps)} pas aujourd'hui")
            .setContentText("Podomètre Horizon en temps réel")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(pi)
            .build()
    }

    companion object {
        private const val CHANNEL = "steps_live"
        private const val ID = 4244

        @Volatile
        var running = false
            private set

        /** Demarre ou arrete le service selon les reglages. */
        fun sync(ctx: Context, s: Settings = SettingsStore.load(ctx)) {
            val intent = Intent(ctx, StepService::class.java)
            try {
                if (s.stepsLive && s.showSteps && Repository.hasStepSensor(ctx) && Repository.hasStepPermission(ctx)) {
                    ContextCompat.startForegroundService(ctx, intent)
                } else {
                    ctx.stopService(intent)
                }
            } catch (t: Throwable) {
                android.util.Log.w("Horizon", "Demarrage du podometre temps reel refuse", t)
            }
        }

        /** Mise a jour legere : seul le texte du compteur change, sans redessiner le widget. */
        fun pushSteps(ctx: Context, steps: Int) {
            try {
                val mgr = AppWidgetManager.getInstance(ctx)
                val nf = NumberFormat.getIntegerInstance(Locale.FRANCE)
                for ((kind, cls) in WidgetUpdater.providers) {
                    val ids = mgr.getAppWidgetIds(ComponentName(ctx, cls))
                    if (ids.isEmpty()) continue
                    val rv = RemoteViews(ctx.packageName, kind.layout)
                    rv.setTextViewText(R.id.steps, if (kind == WidgetKind.MEDIUM) nf.format(steps) else "${nf.format(steps)} pas")
                    mgr.partiallyUpdateAppWidget(ids, rv)
                }
            } catch (_: Exception) {
            }
        }
    }
}
