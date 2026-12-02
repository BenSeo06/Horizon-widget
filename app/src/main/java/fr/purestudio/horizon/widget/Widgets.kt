package fr.purestudio.horizon.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import fr.purestudio.horizon.data.Repository
import fr.purestudio.horizon.data.SettingsStore
import fr.purestudio.horizon.ui.MainActivity
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

abstract class BaseWidget(private val kind: WidgetKind) : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetUpdater.updateOne(context, appWidgetManager, it, kind) }
        WidgetUpdater.schedule(context, replace = false)
        val s = SettingsStore.load(context)
        val age = System.currentTimeMillis() - Repository.lastSync(context)
        if (age > s.refreshMinutes * 60_000L) WidgetUpdater.refreshNow(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        WidgetUpdater.updateOne(context, appWidgetManager, appWidgetId, kind)
    }

    override fun onEnabled(context: Context) {
        WidgetUpdater.schedule(context, replace = false)
        WidgetUpdater.refreshNow(context)
    }

    override fun onDisabled(context: Context) {
        if (!WidgetUpdater.hasWidgets(context)) WidgetUpdater.cancel(context)
    }
}

class Widget4x1 : BaseWidget(WidgetKind.SMALL)
class Widget4x2 : BaseWidget(WidgetKind.MEDIUM)
class Widget4x3 : BaseWidget(WidgetKind.LARGE)

object WidgetUpdater {
    private const val PERIODIC = "horizon_periodic"
    private const val NOW = "horizon_now"

    val providers: Map<WidgetKind, Class<out AppWidgetProvider>> = mapOf(
        WidgetKind.SMALL to Widget4x1::class.java,
        WidgetKind.MEDIUM to Widget4x2::class.java,
        WidgetKind.LARGE to Widget4x3::class.java
    )

    fun kindOf(className: String?): WidgetKind? =
        providers.entries.firstOrNull { it.value.name == className }?.key

    fun updateAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        for ((kind, cls) in providers) {
            mgr.getAppWidgetIds(ComponentName(ctx, cls)).forEach { updateOne(ctx, mgr, it, kind) }
        }
    }

    fun updateOne(ctx: Context, mgr: AppWidgetManager, id: Int, kind: WidgetKind) {
        try {
            val opts = mgr.getAppWidgetOptions(id)
            val w = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: kind.defW
            val h = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: kind.defH
            val s = SettingsStore.load(ctx)
            val rv = WidgetRenderer.build(ctx, kind, s, Repository.cachedWeather(ctx), w, h, id)
            mgr.updateAppWidget(id, rv)
        } catch (e: Exception) {
            android.util.Log.e("Horizon", "Rendu du widget impossible", e)
        }
    }

    fun hasWidgets(ctx: Context): Boolean {
        val mgr = AppWidgetManager.getInstance(ctx)
        return providers.values.any { mgr.getAppWidgetIds(ComponentName(ctx, it)).isNotEmpty() }
    }

    fun schedule(ctx: Context, replace: Boolean) {
        val minutes = SettingsStore.load(ctx).refreshMinutes.coerceAtLeast(15).toLong()
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(minutes, TimeUnit.MINUTES).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            PERIODIC,
            if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            req
        )
        // lecture du podometre toutes les 15 minutes, sans reseau
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            "horizon_steps",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<StepsWorker>(15, TimeUnit.MINUTES).build()
        )
    }

    fun refreshNow(ctx: Context) {
        val req = OneTimeWorkRequestBuilder<RefreshWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, req)
    }

    fun cancel(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork(PERIODIC)
    }
}

class StepsWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        try {
            if (SettingsStore.load(applicationContext).showSteps) {
                Repository.updateSteps(applicationContext)
                WidgetUpdater.updateAll(applicationContext)
            }
        } catch (_: Exception) {
        }
        return Result.success()
    }
}

class RefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        try {
            Repository.updateSteps(ctx)
        } catch (_: Exception) {
        }
        val error = Repository.refresh(ctx)
        WidgetUpdater.updateAll(ctx)
        if (error == null) try {
            fr.purestudio.horizon.data.Alerts.maybeRain(ctx)
        } catch (_: Exception) {
        }
        return if (error != null && runAttemptCount < 2) Result.retry() else Result.success()
    }
}

class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_REFRESH = "fr.purestudio.horizon.REFRESH"
        const val ACTION_TOGGLE = "fr.purestudio.horizon.TOGGLE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            android.app.AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED -> WidgetUpdater.updateAll(context)
            ACTION_REFRESH -> {
                // lecture immediate du podometre, puis meteo
                val pending = goAsync()
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
                    try {
                        Repository.updateSteps(context)
                    } catch (_: Exception) {
                    }
                    WidgetUpdater.updateAll(context)
                    pending.finish()
                }
                WidgetUpdater.refreshNow(context)
            }
            ACTION_TOGGLE -> {
                SettingsStore.toggleForecastMode(context)
                WidgetUpdater.updateAll(context)
            }
        }
    }
}

/** Apres une mise a jour de l'appli : redessine les widgets et relance les taches. */
class PackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED && intent.action != Intent.ACTION_BOOT_COMPLETED) return
        StepService.sync(context)
        WidgetUpdater.updateAll(context)
        WidgetUpdater.schedule(context, replace = true)
        fr.purestudio.horizon.data.Updater.cleanup(context)
        fr.purestudio.horizon.data.Updater.schedule(context, SettingsStore.load(context).autoUpdate)
        WidgetUpdater.refreshNow(context)
    }
}

/** Activite invisible : lance l'actualisation puis ouvre l'application Meteo. */
class TapActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WidgetUpdater.refreshNow(this)
        val target = WeatherApps.launchIntent(this, SettingsStore.load(this).weatherApp)
            ?: Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, "detail")
        try {
            startActivity(target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
        finish()
    }
}

object ClockApps {
    private val KNOWN = listOf(
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.coloros.alarmclock",
        "com.oplus.alarmclock",
        "com.oneplus.deskclock",
        "com.sec.android.app.clockpackage",
        "com.huawei.deskclock",
        "com.hihonor.deskclock",
        "com.android.alarmclock",
        "com.motorola.timeweatherwidget",
        "com.asus.deskclock",
        "com.vivo.alarmclock",
        "com.transsion.deskclock",
        "com.nothing.deskclock"
    )

    /** Paquet de l'application Horloge du telephone, si on la trouve. */
    fun detect(ctx: Context): String? {
        val pm = ctx.packageManager
        KNOWN.firstOrNull { pm.getLaunchIntentForPackage(it) != null }?.let { return it }
        // sinon : l'application qui sait afficher les alarmes
        return try {
            Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).resolveActivity(pm)?.packageName
                ?.takeIf { it != "android" && pm.getLaunchIntentForPackage(it) != null }
        } catch (e: Exception) {
            null
        }
    }

    /** Intention fiable pour ouvrir l'horloge : l'application elle-meme, puis les alarmes, puis les reglages de date. */
    fun launchIntent(ctx: Context, chosen: String = ""): Intent {
        val pm = ctx.packageManager
        if (chosen.isNotBlank()) pm.getLaunchIntentForPackage(chosen)?.let { return it }
        detect(ctx)?.let { pkg -> pm.getLaunchIntentForPackage(pkg)?.let { return it } }
        val alarms = Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)
        if (try { alarms.resolveActivity(pm) != null } catch (e: Exception) { false }) return alarms
        return Intent(android.provider.Settings.ACTION_DATE_SETTINGS)
    }
}

object WeatherApps {
    private val KNOWN = listOf(
        "com.miui.weather2",
        "com.coloros.weather2",
        "com.oplus.weather",
        "com.oneplus.weather",
        "net.oneplus.weather",
        "com.sec.android.daemonapp",
        "com.huawei.android.totemweather",
        "com.hihonor.android.totemweather",
        "com.google.android.apps.weather",
        "fr.meteo",
        "com.lachainemeteo.androidapp",
        "com.accuweather.android",
        "com.weather.Weather",
        "org.breezyweather"
    )

    fun detect(ctx: Context): String? =
        KNOWN.firstOrNull { ctx.packageManager.getLaunchIntentForPackage(it) != null }

    fun launchIntent(ctx: Context, chosen: String): Intent? {
        val pkg = chosen.ifBlank { detect(ctx) } ?: return null
        return ctx.packageManager.getLaunchIntentForPackage(pkg)
    }
}
