package fr.purestudio.horizon.data

import fr.purestudio.horizon.R
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.roundToInt

enum class Sky { CLEAR, PARTLY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, STORM }

data class HourPoint(
    val time: LocalDateTime,
    val temp: Double,
    val code: Int,
    val isDay: Boolean,
    val precipProb: Int = -1,
    val uv: Double = Double.NaN
)
data class DayPoint(
    val date: LocalDate,
    val code: Int,
    val max: Double,
    val min: Double,
    val sunrise: LocalDateTime?,
    val sunset: LocalDateTime?,
    val precipProb: Int = -1,
    val precipSum: Double = Double.NaN,
    val uvMax: Double = Double.NaN
)

data class Weather(
    val zone: ZoneId,
    val temp: Double,
    val apparent: Double,
    val humidity: Double,
    val wind: Double,
    val code: Int,
    val hours: List<HourPoint>,
    val days: List<DayPoint>,
    val windDir: Double = Double.NaN,
    val pressure: Double = Double.NaN
) {
    /** Position du soleil dans sa course : 0 = lever, 1 = coucher ; null la nuit. */
    fun sunProgress(): Float? {
        val t = today() ?: return null
        val rise = t.sunrise ?: return null
        val set = t.sunset ?: return null
        val n = now()
        if (n.isBefore(rise) || n.isAfter(set)) return null
        val total = java.time.Duration.between(rise, set).toMinutes().coerceAtLeast(1)
        return (java.time.Duration.between(rise, n).toMinutes().toFloat() / total).coerceIn(0f, 1f)
    }

    /** 1 au lever / coucher exact, 0 a plus de 75 minutes : sert au degrade aube / crepuscule. */
    fun twilightFactor(): Float {
        val t = today() ?: return 0f
        val n = now()
        val m = listOfNotNull(t.sunrise, t.sunset).minOfOrNull { kotlin.math.abs(java.time.Duration.between(it, n).toMinutes()) } ?: return 0f
        return (1f - m / 75f).coerceIn(0f, 1f)
    }

    fun currentHour(): HourPoint? {
        val n = now()
        return hours.lastOrNull { !it.time.isAfter(n) }
    }

    fun uvNow(): Double = currentHour()?.uv ?: Double.NaN

    /** Aujourd'hui inclus. */
    fun upcomingDays(count: Int): List<DayPoint> {
        val d = now().toLocalDate()
        return days.filter { !it.date.isBefore(d) }.take(count)
    }

    /** Prochain lever ou coucher du soleil : (estUnLever, heure). */
    fun nextSunEvent(): Pair<Boolean, LocalDateTime>? {
        val n = now()
        return days.flatMap { listOfNotNull(it.sunrise?.let { t -> true to t }, it.sunset?.let { t -> false to t }) }
            .filter { it.second.isAfter(n) }
            .minByOrNull { it.second }
    }

    fun now(): LocalDateTime = LocalDateTime.now(zone)

    fun today(): DayPoint? {
        val d = now().toLocalDate()
        return days.firstOrNull { it.date == d } ?: days.firstOrNull()
    }

    /** Jour/nuit calcule a partir du lever/coucher du soleil, toujours juste meme si les donnees ont vieilli. */
    fun isDayNow(): Boolean {
        val t = today() ?: return true
        val n = now()
        val rise = t.sunrise ?: return n.hour in 7..19
        val set = t.sunset ?: return n.hour in 7..19
        return n.isAfter(rise) && n.isBefore(set)
    }

    fun isTwilightNow(): Boolean {
        val t = today() ?: return false
        val n = now()
        fun near(x: LocalDateTime?) = x != null && kotlin.math.abs(java.time.Duration.between(x, n).toMinutes()) <= 40
        return near(t.sunrise) || near(t.sunset)
    }

    /** Code courant : on prend la prevision de l'heure en cours si disponible (plus fiable apres quelques heures). */
    fun currentCode(): Int {
        val n = now()
        val h = hours.lastOrNull { !it.time.isAfter(n) } ?: return code
        return if (java.time.Duration.between(h.time, n).toMinutes() < 60) h.code else code
    }

    fun nextHours(count: Int): List<HourPoint> {
        val n = now()
        return hours.filter { it.time.isAfter(n) }.take(count)
    }

    /** Semaine en cours, du lundi au dimanche (null si un jour manque dans les donnees). */
    fun weekDays(): List<Pair<LocalDate, DayPoint?>> {
        val monday = now().toLocalDate().with(java.time.DayOfWeek.MONDAY)
        return (0L until 7L).map { i ->
            val d = monday.plusDays(i)
            d to days.firstOrNull { it.date == d }
        }
    }

    fun nextDays(count: Int): List<DayPoint> {
        val d = now().toLocalDate()
        return days.filter { it.date.isAfter(d) }.take(count)
    }

    companion object {
        private fun JSONArray?.dbl(i: Int): Double {
            if (this == null || i >= length() || isNull(i)) return Double.NaN
            return optDouble(i, Double.NaN)
        }

        private fun JSONArray?.int(i: Int, def: Int): Int {
            if (this == null || i >= length() || isNull(i)) return def
            return optInt(i, def)
        }

        private fun JSONArray?.str(i: Int): String? {
            if (this == null || i >= length() || isNull(i)) return null
            return optString(i, null)
        }

        private fun JSONObject.dbl(key: String): Double =
            if (has(key) && !isNull(key)) optDouble(key, Double.NaN) else Double.NaN

        fun parse(json: String): Weather {
            val o = JSONObject(json)
            val zone = try {
                ZoneId.of(o.optString("timezone", "UTC"))
            } catch (e: Exception) {
                ZoneId.systemDefault()
            }

            val h = o.optJSONObject("hourly")
            val hTime = h?.optJSONArray("time")
            val hTemp = h?.optJSONArray("temperature_2m")
            val hCode = h?.optJSONArray("weather_code")
            val hDay = h?.optJSONArray("is_day")
            val hProb = h?.optJSONArray("precipitation_probability")
            val hUv = h?.optJSONArray("uv_index")
            val hours = mutableListOf<HourPoint>()
            var lastCode = 0
            if (hTime != null) {
                for (i in 0 until hTime.length()) {
                    val t = hTemp.dbl(i)
                    if (t.isNaN()) continue
                    val c = hCode.int(i, lastCode).also { lastCode = it }
                    val time = LocalDateTime.parse(hTime.getString(i))
                    val day = hDay.int(i, if (time.hour in 7..18) 1 else 0) == 1
                    hours += HourPoint(time, t, c, day, hProb.int(i, -1), hUv.dbl(i))
                }
            }

            val d = o.optJSONObject("daily")
            val dTime = d?.optJSONArray("time")
            val dCode = d?.optJSONArray("weather_code")
            val dMax = d?.optJSONArray("temperature_2m_max")
            val dMin = d?.optJSONArray("temperature_2m_min")
            val dRise = d?.optJSONArray("sunrise")
            val dSet = d?.optJSONArray("sunset")
            val dProb = d?.optJSONArray("precipitation_probability_max")
            val dSum = d?.optJSONArray("precipitation_sum")
            val dUv = d?.optJSONArray("uv_index_max")
            val days = mutableListOf<DayPoint>()
            if (dTime != null) {
                for (i in 0 until dTime.length()) {
                    val max = dMax.dbl(i)
                    val min = dMin.dbl(i)
                    if (max.isNaN() || min.isNaN()) continue
                    days += DayPoint(
                        date = LocalDate.parse(dTime.getString(i)),
                        code = dCode.int(i, 0),
                        max = max,
                        min = min,
                        sunrise = dRise.str(i)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() },
                        sunset = dSet.str(i)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() },
                        precipProb = dProb.int(i, -1),
                        precipSum = dSum.dbl(i),
                        uvMax = dUv.dbl(i)
                    )
                }
            }

            val c = o.optJSONObject("current") ?: JSONObject()
            val nowHour = LocalDateTime.now(zone)
            val fallbackHour = hours.lastOrNull { !it.time.isAfter(nowHour) } ?: hours.firstOrNull()
            var temp = c.dbl("temperature_2m")
            if (temp.isNaN()) temp = fallbackHour?.temp ?: Double.NaN
            var apparent = c.dbl("apparent_temperature")
            if (apparent.isNaN()) apparent = temp
            val code = if (c.has("weather_code") && !c.isNull("weather_code")) c.optInt("weather_code")
            else fallbackHour?.code ?: 0

            return Weather(
                zone = zone,
                temp = temp,
                apparent = apparent,
                humidity = c.dbl("relative_humidity_2m"),
                wind = c.dbl("wind_speed_10m"),
                code = code,
                hours = hours,
                days = days,
                windDir = c.dbl("wind_direction_10m"),
                pressure = c.dbl("pressure_msl")
            )
        }
    }
}

object WeatherCodes {
    fun sky(code: Int): Sky = when (code) {
        0, 1 -> Sky.CLEAR
        2 -> Sky.PARTLY
        3 -> Sky.CLOUDY
        45, 48 -> Sky.FOG
        51, 53, 55, 56, 57 -> Sky.DRIZZLE
        61, 63, 65, 66, 67, 80, 81, 82 -> Sky.RAIN
        71, 73, 75, 77, 85, 86 -> Sky.SNOW
        95, 96, 99 -> Sky.STORM
        else -> Sky.CLOUDY
    }

    /** Cle d'icone, utilisee pour les icones vectorielles comme pour les emojis personnalises. */
    fun key(code: Int, isDay: Boolean): String = when (sky(code)) {
        Sky.CLEAR -> if (isDay) "sun" else "moon"
        Sky.PARTLY -> if (isDay) "partly_day" else "partly_night"
        Sky.CLOUDY -> "cloud"
        Sky.FOG -> "fog"
        Sky.DRIZZLE -> "drizzle"
        Sky.RAIN -> "rain"
        Sky.SNOW -> "snow"
        Sky.STORM -> "storm"
    }

    fun iconForKey(key: String): Int = when (key) {
        "sun" -> R.drawable.ic_w_sun
        "moon" -> R.drawable.ic_w_moon
        "partly_day" -> R.drawable.ic_w_partly_day
        "partly_night" -> R.drawable.ic_w_partly_night
        "fog" -> R.drawable.ic_w_fog
        "drizzle" -> R.drawable.ic_w_drizzle
        "rain" -> R.drawable.ic_w_rain
        "snow" -> R.drawable.ic_w_snow
        "storm" -> R.drawable.ic_w_storm
        else -> R.drawable.ic_w_cloud
    }

    fun icon(code: Int, isDay: Boolean): Int = iconForKey(key(code, isDay))

    fun label(code: Int, isDay: Boolean): String = when (code) {
        0 -> if (isDay) "Ensoleillé" else "Nuit claire"
        1 -> if (isDay) "Plutôt ensoleillé" else "Plutôt dégagé"
        2 -> "Partiellement nuageux"
        3 -> "Couvert"
        45, 48 -> "Brouillard"
        51, 53, 55 -> "Bruine"
        56, 57 -> "Bruine verglaçante"
        61 -> "Pluie faible"
        63 -> "Pluie"
        65 -> "Forte pluie"
        66, 67 -> "Pluie verglaçante"
        71 -> "Neige faible"
        73 -> "Neige"
        75 -> "Forte neige"
        77 -> "Grains de neige"
        80, 81 -> "Averses"
        82 -> "Fortes averses"
        85, 86 -> "Averses de neige"
        95 -> "Orage"
        96, 99 -> "Orage et grêle"
        else -> "—"
    }

    /** Code representatif pour l'apercu d'une condition forcee. */
    fun codeFor(p: PreviewCondition): Int = when (p) {
        PreviewCondition.CLEAR_DAY, PreviewCondition.CLEAR_NIGHT, PreviewCondition.TWILIGHT -> 0
        PreviewCondition.CLOUDY -> 3
        PreviewCondition.RAIN -> 63
        PreviewCondition.SNOW -> 73
        PreviewCondition.STORM -> 95
        PreviewCondition.FOG -> 45
        PreviewCondition.CURRENT -> 0
    }
}

object Units {
    fun temp(c: Double, unit: TempUnit): String {
        if (c.isNaN()) return "--°"
        val v = if (unit == TempUnit.F) c * 9.0 / 5.0 + 32.0 else c
        return "${v.roundToInt()}°"
    }

    fun wind(kmh: Double, unit: WindUnit): String {
        if (kmh.isNaN()) return "--"
        return when (unit) {
            WindUnit.KMH -> "${kmh.roundToInt()} km/h"
            WindUnit.MS -> "${(kmh / 3.6).roundToInt()} m/s"
            WindUnit.MPH -> "${(kmh / 1.609).roundToInt()} mph"
        }
    }
}
