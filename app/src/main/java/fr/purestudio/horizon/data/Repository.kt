package fr.purestudio.horizon.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.util.Locale
import kotlin.coroutines.resume

data class CityResult(val name: String, val detail: String, val lat: Double, val lon: Double)
data class UpdateInfo(val versionName: String, val versionCode: Int, val apkUrl: String?, val pageUrl: String)

object Repository {
    private const val CACHE = "horizon_cache"

    private fun cache(ctx: Context) = ctx.applicationContext.getSharedPreferences(CACHE, Context.MODE_PRIVATE)

    // ---------- Reseau ----------

    private fun httpGet(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        conn.setRequestProperty("User-Agent", "Horizon-Widget/1.0 (Android)")
        conn.setRequestProperty("Accept", "application/json")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun fmt(d: Double) = String.format(Locale.US, "%.4f", d)

    private fun forecastUrl(lat: Double, lon: Double, source: WeatherSource): String {
        val sb = StringBuilder("https://api.open-meteo.com/v1/forecast")
        sb.append("?latitude=").append(fmt(lat))
        sb.append("&longitude=").append(fmt(lon))
        sb.append("&current=temperature_2m,apparent_temperature,relative_humidity_2m,is_day,weather_code,wind_speed_10m,wind_direction_10m,pressure_msl")
        sb.append("&hourly=temperature_2m,weather_code,is_day,precipitation_probability,uv_index")
        sb.append("&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,precipitation_probability_max,precipitation_sum,uv_index_max")
        sb.append("&timezone=auto&past_days=7&forecast_days=8")
        source.model?.let { sb.append("&models=").append(it) }
        return sb.toString()
    }

    // ---------- Cache meteo ----------

    fun cachedWeather(ctx: Context): Weather? {
        val json = cache(ctx).getString("weather_json", null) ?: return null
        return try {
            Weather.parse(json)
        } catch (e: Exception) {
            null
        }
    }

    fun lastSync(ctx: Context): Long = cache(ctx).getLong("weather_time", 0L)
    fun lastSource(ctx: Context): String = cache(ctx).getString("weather_source", "") ?: ""
    fun lastError(ctx: Context): String = cache(ctx).getString("weather_error", "") ?: ""

    fun locationName(ctx: Context, s: Settings): String =
        if (s.locationMode == LocationMode.MANUAL && s.manualName.isNotBlank()) s.manualName
        else cache(ctx).getString("gps_name", null) ?: "Ma position"

    private fun savedGps(ctx: Context): Pair<Double, Double>? {
        val p = cache(ctx)
        val lat = p.getString("gps_lat", null)?.toDoubleOrNull() ?: return null
        val lon = p.getString("gps_lon", null)?.toDoubleOrNull() ?: return null
        return lat to lon
    }

    private fun saveGps(ctx: Context, lat: Double, lon: Double, name: String?) {
        val e = cache(ctx).edit().putString("gps_lat", lat.toString()).putString("gps_lon", lon.toString())
        if (!name.isNullOrBlank()) e.putString("gps_name", name)
        e.apply()
    }

    /** Recupere la position, la meteo et les met en cache. Retourne null si OK, sinon un message d'erreur. */
    suspend fun refresh(ctx: Context): String? = withContext(Dispatchers.IO) {
        val s = SettingsStore.load(ctx)
        var coords: Pair<Double, Double>? = null
        if (s.locationMode == LocationMode.MANUAL && !s.manualLat.isNaN() && !s.manualLon.isNaN()) {
            coords = s.manualLat to s.manualLon
        } else {
            val loc = currentLocation(ctx)
            if (loc != null) {
                coords = loc.latitude to loc.longitude
                saveGps(ctx, loc.latitude, loc.longitude, cityName(ctx, loc.latitude, loc.longitude))
            } else {
                coords = savedGps(ctx)
            }
        }
        if (coords == null) {
            val msg = "Position inconnue : autorisez la localisation ou choisissez une ville"
            cache(ctx).edit().putString("weather_error", msg).apply()
            return@withContext msg
        }
        try {
            val json = httpGet(forecastUrl(coords.first, coords.second, s.source))
            Weather.parse(json) // validation
            cache(ctx).edit()
                .putString("weather_json", json)
                .putLong("weather_time", System.currentTimeMillis())
                .putString("weather_source", s.source.label.substringBefore(" ("))
                .putString("weather_error", "")
                .apply()
            // Qualite de l'air (facultatif : un echec ne bloque rien)
            try {
                val aq = JSONObject(
                    httpGet(
                        "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${fmt(coords.first)}" +
                                "&longitude=${fmt(coords.second)}&current=european_aqi"
                    )
                ).optJSONObject("current")
                val v = if (aq != null && !aq.isNull("european_aqi")) aq.optInt("european_aqi", -1) else -1
                cache(ctx).edit().putInt("aqi", v).apply()
            } catch (_: Exception) {
            }
            null
        } catch (e: Exception) {
            val msg = "Échec de la synchro : ${e.message ?: e.javaClass.simpleName}"
            cache(ctx).edit().putString("weather_error", msg).apply()
            msg
        }
    }

    suspend fun searchCity(query: String): List<CityResult> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=" +
                URLEncoder.encode(query.trim(), "UTF-8") + "&count=10&language=fr&format=json"
        try {
            val arr = JSONObject(httpGet(url)).optJSONArray("results") ?: return@withContext emptyList()
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val detail = listOf(o.optString("admin2"), o.optString("admin1"), o.optString("country"))
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(", ")
                CityResult(o.optString("name"), detail, o.optDouble("latitude"), o.optDouble("longitude"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---------- Localisation ----------

    fun hasLocationPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasFineLocation(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackgroundLocation(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(ctx: Context): Location? {
        if (!hasLocationPermission(ctx)) return null
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = try {
            lm.getProviders(true)
        } catch (e: Exception) {
            emptyList<String>()
        }
        val provider = when {
            LocationManager.NETWORK_PROVIDER in providers -> LocationManager.NETWORK_PROVIDER
            LocationManager.GPS_PROVIDER in providers && hasFineLocation(ctx) -> LocationManager.GPS_PROVIDER
            else -> providers.firstOrNull { it != LocationManager.PASSIVE_PROVIDER }
        }
        val fresh: Location? = if (provider != null) {
            withTimeoutOrNull(12_000) { singleFix(ctx, lm, provider) }
        } else null
        if (fresh != null) return fresh
        return providers.mapNotNull {
            try {
                lm.getLastKnownLocation(it)
            } catch (e: Exception) {
                null
            }
        }.maxByOrNull { it.time }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private suspend fun singleFix(ctx: Context, lm: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { cont ->
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val signal = android.os.CancellationSignal()
                    cont.invokeOnCancellation { signal.cancel() }
                    lm.getCurrentLocation(provider, signal, ctx.mainExecutor) { loc: Location? ->
                        if (cont.isActive) cont.resume(loc)
                    }
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            if (cont.isActive) cont.resume(location)
                        }

                        override fun onProviderDisabled(provider: String) {
                            if (cont.isActive) cont.resume(null)
                        }

                        override fun onProviderEnabled(provider: String) {}
                        override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
                    }
                    cont.invokeOnCancellation { lm.removeUpdates(listener) }
                    lm.requestSingleUpdate(provider, listener, Looper.getMainLooper())
                }
            } catch (e: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }

    @Suppress("DEPRECATION")
    private fun cityName(ctx: Context, lat: Double, lon: Double): String? = try {
        if (!Geocoder.isPresent()) null
        else Geocoder(ctx, Locale.FRANCE).getFromLocation(lat, lon, 1)?.firstOrNull()?.let {
            it.locality ?: it.subAdminArea ?: it.adminArea
        }
    } catch (e: Exception) {
        null
    }

    // ---------- Podometre ----------

    fun hasStepPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun hasStepSensor(ctx: Context): Boolean {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return false
        return sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
    }

    /** Pas du jour, ou null si capteur/permission indisponible. */
    fun stepsToday(ctx: Context): Int? {
        if (!hasStepSensor(ctx) || !hasStepPermission(ctx)) return null
        val p = cache(ctx)
        val day = p.getString("steps_day", null)
        return if (day == LocalDate.now().toString()) p.getInt("steps_today", 0) else 0
    }

    private suspend fun readStepCounter(ctx: Context): Float? {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return null
        val sensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return null
        return withTimeoutOrNull(8_000) {
            suspendCancellableCoroutine<Float?> { cont ->
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        sm.unregisterListener(this)
                        if (cont.isActive) cont.resume(event.values.firstOrNull())
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
                }
                cont.invokeOnCancellation { sm.unregisterListener(listener) }
                val ok = sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_FASTEST, 0)
                // force le capteur a livrer tout de suite sa derniere valeur, meme telephone immobile
                try {
                    sm.flush(listener)
                } catch (_: Exception) {
                }
                if (!ok && cont.isActive) cont.resume(null)
            }
        }
    }

    suspend fun updateSteps(ctx: Context) {
        if (!hasStepSensor(ctx) || !hasStepPermission(ctx)) return
        val counter = readStepCounter(ctx)?.toLong() ?: return
        applyCounter(ctx, counter)
    }

    /** Integre une lecture du capteur (total depuis le demarrage du telephone) et retourne les pas du jour. */
    @Synchronized
    fun applyCounter(ctx: Context, counter: Long): Int {
        val p = cache(ctx)
        val today = LocalDate.now().toString()
        val now = System.currentTimeMillis()

        // Correctif unique : les versions precedentes pouvaient gonfler le total du jour
        if (!p.getBoolean("steps_fix_2", false)) {
            p.edit()
                .putBoolean("steps_fix_2", true)
                .putString("steps_day", today)
                .putInt("steps_today", 0)
                .putLong("steps_last_counter", counter)
                .putLong("steps_time", now)
                .putLong("steps_boot", now - android.os.SystemClock.elapsedRealtime())
                .apply()
            saveHistory(ctx, today, 0)
            return 0
        }

        val day = p.getString("steps_day", null)
        val last = p.getLong("steps_last_counter", -1L)
        val lastTime = p.getLong("steps_time", 0L)
        val current = if (day == today) p.getInt("steps_today", 0) else 0

        // Le compteur du capteur ne repart de zero qu'au redemarrage du telephone :
        // on le detecte par l'heure de demarrage, jamais par une simple valeur plus petite.
        val boot = now - android.os.SystemClock.elapsedRealtime()
        val storedBoot = p.getLong("steps_boot", boot)
        val rebooted = kotlin.math.abs(boot - storedBoot) > 120_000L

        if (!rebooted && last >= 0 && counter < last) {
            // valeur ancienne ou arrivee dans le desordre : on l'ignore
            return current
        }

        var delta = when {
            last < 0 -> 0L
            rebooted -> counter
            else -> counter - last
        }
        // garde-fou : personne ne fait plus de 4 pas par seconde
        val elapsedSec = ((now - lastTime) / 1000L).coerceAtLeast(0L)
        if (delta < 0 || delta > elapsedSec * 4 + 60) delta = 0

        // Filtre des faux pas : un petit paquet isole (telephone pris en main, secousse) n'est pas compte.
        // Les pas ne sont valides qu'a partir de 12 pas enchaines sans pause de plus de 12 secondes.
        val e = p.edit()
        if (delta > 0 && SettingsStore.load(ctx).stepsFilter) {
            val gap = now - p.getLong("steps_inc_time", 0L)
            val chained = gap <= 12_000L
            val walking = chained && p.getBoolean("steps_walking", false)
            var pending = if (chained) p.getInt("steps_pending", 0) else 0
            if (walking) {
                // marche en cours : chaque pas compte
            } else {
                pending += delta.toInt()
                if (pending >= 12) {
                    delta = pending.toLong()
                    pending = 0
                    e.putBoolean("steps_walking", true)
                } else {
                    delta = 0
                    e.putBoolean("steps_walking", false)
                }
            }
            e.putInt("steps_pending", pending).putLong("steps_inc_time", now)
        }

        val steps = when {
            last < 0 -> 0
            day == today -> current + delta.toInt()
            // nouveau jour : les pas faits depuis la derniere lecture de la veille comptent pour aujourd'hui,
            // sauf si cette lecture est trop ancienne pour savoir a quel jour ils appartiennent
            now - lastTime < 8 * 3600_000L -> delta.toInt()
            else -> 0
        }
        e
            .putLong("steps_time", now)
            .putLong("steps_boot", boot)
            .putString("steps_day", today)
            .putLong("steps_last_counter", counter)
            .putInt("steps_today", steps)
            .apply()
        saveHistory(ctx, today, steps)
        return steps
    }

    private fun saveHistory(ctx: Context, day: String, steps: Int) {
        try {
            val p = cache(ctx)
            val o = JSONObject(p.getString("steps_hist", "{}") ?: "{}")
            o.put(day, steps)
            val limit = LocalDate.now().minusDays(14).toString()
            val old = o.keys().asSequence().filter { it < limit }.toList()
            old.forEach { o.remove(it) }
            p.edit().putString("steps_hist", o.toString()).apply()
        } catch (_: Exception) {
        }
    }

    /** Pas des 7 derniers jours (aujourd'hui en dernier). */
    fun stepsHistory(ctx: Context): List<Pair<LocalDate, Int>> {
        val o = try {
            JSONObject(cache(ctx).getString("steps_hist", "{}") ?: "{}")
        } catch (e: Exception) {
            JSONObject()
        }
        val today = LocalDate.now()
        return (6 downTo 0).map { i ->
            val d = today.minusDays(i.toLong())
            d to (if (i == 0) (stepsToday(ctx) ?: 0) else o.optInt(d.toString(), 0))
        }
    }

    fun aqi(ctx: Context): Int = cache(ctx).getInt("aqi", -1)

    /** Prochaine alarme du telephone, ex. "07:00" ou "sam. 07:00". */
    fun nextAlarm(ctx: Context): String? = try {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        am.nextAlarmClock?.let { info ->
            val t = java.time.Instant.ofEpochMilli(info.triggerTime).atZone(java.time.ZoneId.systemDefault())
            val soon = info.triggerTime - System.currentTimeMillis() < 24 * 3600_000L
            t.format(java.time.format.DateTimeFormatter.ofPattern(if (soon) "HH:mm" else "EEE HH:mm", Locale.FRANCE))
        }
    } catch (e: Exception) {
        null
    }

    /** Valeur brute du capteur : total de pas depuis l'allumage du telephone. */
    fun stepsRaw(ctx: Context): Long = cache(ctx).getLong("steps_last_counter", -1L)

    fun stepsLastRead(ctx: Context): Long = cache(ctx).getLong("steps_time", 0L)

    fun resetSteps(ctx: Context) {
        saveHistory(ctx, LocalDate.now().toString(), 0)
        cache(ctx).edit()
            .putString("steps_day", LocalDate.now().toString())
            .putInt("steps_today", 0)
            .apply()
    }

    // ---------- Mises a jour GitHub ----------

    suspend fun checkUpdate(repo: String): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val o = JSONObject(httpGet("https://api.github.com/repos/$repo/releases/latest"))
            val tag = o.optString("tag_name").removePrefix("v")
            val code = tag.substringAfterLast('.').toIntOrNull() ?: 0
            val assets = o.optJSONArray("assets")
            var apk: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk")) {
                        apk = a.optString("browser_download_url"); break
                    }
                }
            }
            UpdateInfo(tag, code, apk, o.optString("html_url", "https://github.com/$repo/releases"))
        } catch (e: Exception) {
            null
        }
    }
}
