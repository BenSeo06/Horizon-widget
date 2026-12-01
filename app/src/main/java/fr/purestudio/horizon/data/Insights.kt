package fr.purestudio.horizon.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import fr.purestudio.horizon.R
import fr.purestudio.horizon.ui.MainActivity
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt

/** Petites analyses "intelligentes" a partir des previsions. */
object Insights {

    private fun wet(h: HourPoint): Boolean {
        val sky = WeatherCodes.sky(h.code)
        return sky == Sky.RAIN || sky == Sky.DRIZZLE || sky == Sky.STORM
    }

    private fun hh(h: HourPoint) = "${h.time.hour}h"

    /** Une phrase courte sur ce qui compte dans les 12 prochaines heures. */
    fun smart(w: Weather, s: Settings): String {
        val n = w.now()
        val upcoming = w.hours.filter { it.time.isAfter(n) }.take(12)
        val cur = WeatherCodes.sky(w.currentCode())

        if (cur != Sky.STORM) upcoming.firstOrNull { WeatherCodes.sky(it.code) == Sky.STORM }?.let { return "Orage vers ${hh(it)}" }
        if (cur != Sky.SNOW) upcoming.firstOrNull { WeatherCodes.sky(it.code) == Sky.SNOW }?.let { return "Neige vers ${hh(it)}" }

        if (cur == Sky.RAIN || cur == Sky.DRIZZLE || cur == Sky.STORM) {
            val end = upcoming.firstOrNull { !wet(it) }
            return if (end != null) "Accalmie vers ${hh(end)}" else "Pluie pour plusieurs heures"
        }
        upcoming.firstOrNull { wet(it) }?.let { return "Pluie vers ${hh(it)}" }

        val coldest = upcoming.minByOrNull { it.temp }
        if (coldest != null && coldest.temp <= 0.0) return "Gel vers ${hh(coldest)} (${Units.temp(coldest.temp, s.tempUnit)})"
        if (!w.wind.isNaN() && w.wind >= 50) return "Vent fort"

        val today = w.today()
        if (today != null && today.max >= 30) return "Jusqu'à ${Units.temp(today.max, s.tempUnit)} aujourd'hui"
        val uv = w.uvNow()
        if (!uv.isNaN() && uv >= 6) return "UV élevé (${uv.roundToInt()})"

        val tomorrow = w.nextDays(1).firstOrNull()
        if (today != null && tomorrow != null) {
            val diff = (tomorrow.max - today.max).roundToInt()
            if (diff >= 5) return "+$diff° demain"
            if (diff <= -5) return "$diff° demain"
            if (WeatherCodes.sky(tomorrow.code) in listOf(Sky.RAIN, Sky.DRIZZLE, Sky.STORM)) return "Pluie demain"
        }
        return "Pas de pluie prévue"
    }

    // ---------- Lune ----------

    /** Phase de la lune entre 0 et 1 (0 = nouvelle lune, 0.5 = pleine lune). */
    fun moonPhase(at: Instant = Instant.now()): Double {
        val days = (at.toEpochMilli() / 86_400_000.0) - 10962.76 // nouvelle lune du 6 janvier 2000
        val p = (days / 29.530588853) % 1.0
        return if (p < 0) p + 1.0 else p
    }

    fun moonName(p: Double): String = when {
        p < 0.03 || p >= 0.97 -> "Nouvelle lune"
        p < 0.22 -> "Premier croissant"
        p < 0.28 -> "Premier quartier"
        p < 0.47 -> "Gibbeuse croissante"
        p < 0.53 -> "Pleine lune"
        p < 0.72 -> "Gibbeuse décroissante"
        p < 0.78 -> "Dernier quartier"
        else -> "Dernier croissant"
    }

    fun moonIllumination(p: Double): Int = ((1 - kotlin.math.cos(2 * Math.PI * p)) / 2 * 100).roundToInt()

    // ---------- Libelles ----------

    fun uvLabel(uv: Double): String = when {
        uv.isNaN() -> "—"
        uv < 3 -> "faible"
        uv < 6 -> "modéré"
        uv < 8 -> "élevé"
        uv < 11 -> "très élevé"
        else -> "extrême"
    }

    fun aqiLabel(aqi: Int): String = when {
        aqi < 0 -> "—"
        aqi <= 20 -> "bon"
        aqi <= 40 -> "correct"
        aqi <= 60 -> "moyen"
        aqi <= 80 -> "médiocre"
        aqi <= 100 -> "mauvais"
        else -> "très mauvais"
    }

    fun windDir(deg: Double): String {
        if (deg.isNaN()) return ""
        val names = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")
        return names[(((deg % 360) + 360) % 360 / 45.0).roundToInt() % 8]
    }

    /** Ligne d'infos du widget, selon les elements choisis. */
    fun infoLine(ctx: Context, w: Weather, s: Settings): String = infoItems(ctx, w, s).joinToString(" · ")

    fun infoItems(ctx: Context, w: Weather, s: Settings): List<String> =
        InfoItem.parse(s.infoItems).mapNotNull { item ->
            when (item) {
                InfoItem.SMART -> smart(w, s)
                InfoItem.FEELS -> if (w.apparent.isNaN()) null else "Ressenti ${Units.temp(w.apparent, s.tempUnit)}"
                InfoItem.WIND -> if (w.wind.isNaN()) null else "Vent ${Units.wind(w.wind, s.windUnit)}"
                InfoItem.HUMIDITY -> if (w.humidity.isNaN()) null else "Hum. ${w.humidity.toInt()} %"
                InfoItem.RAIN -> w.today()?.precipProb?.takeIf { it >= 0 }?.let { "Pluie $it %" }
                InfoItem.UV -> w.uvNow().takeIf { !it.isNaN() }?.let { "UV ${it.roundToInt()}" }
                InfoItem.AQI -> Repository.aqi(ctx).takeIf { it >= 0 }?.let { "Air ${aqiLabel(it)}" }
                InfoItem.SUN -> w.nextSunEvent()?.let { (rise, t) ->
                    (if (rise) "Lever " else "Coucher ") + t.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
                }
                InfoItem.ALARM -> Repository.nextAlarm(ctx)?.let { "Alarme $it" }
            }
        }
}

/** Notification "pluie dans les 2 heures". */
object Alerts {
    private const val CHANNEL = "rain"
    private const val ID = 4243

    fun maybeRain(ctx: Context) {
        val s = SettingsStore.load(ctx)
        if (!s.rainAlert) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val w = Repository.cachedWeather(ctx) ?: return
        val cur = WeatherCodes.sky(w.currentCode())
        if (cur == Sky.RAIN || cur == Sky.DRIZZLE || cur == Sky.STORM || cur == Sky.SNOW) return
        val n = w.now()
        val hit = w.hours.firstOrNull {
            it.time.isAfter(n) && !it.time.isAfter(n.plusHours(2)) &&
                    WeatherCodes.sky(it.code) in listOf(Sky.RAIN, Sky.DRIZZLE, Sky.STORM, Sky.SNOW)
        } ?: return

        val prefs = ctx.getSharedPreferences("horizon_alerts", Context.MODE_PRIVATE)
        val last = prefs.getLong("last_rain", 0L)
        if (abs(System.currentTimeMillis() - last) < 4 * 3600_000L) return
        prefs.edit().putLong("last_rain", System.currentTimeMillis()).apply()

        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Alertes pluie", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = Intent(ctx, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_PAGE, "detail")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, ID, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val what = when (WeatherCodes.sky(hit.code)) {
            Sky.SNOW -> "Neige"
            Sky.STORM -> "Orage"
            else -> "Pluie"
        }
        val prob = if (hit.precipProb >= 0) " · probabilité ${hit.precipProb} %" else ""
        val n2 = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_mono)
            .setContentTitle("$what attendue vers ${hit.time.hour}h")
            .setContentText("${Repository.locationName(ctx, s)}$prob")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(ID, n2)
    }
}
