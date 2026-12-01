package fr.purestudio.horizon.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.widget.RemoteViews
import fr.purestudio.horizon.data.IconStyle
import fr.purestudio.horizon.data.Settings
import fr.purestudio.horizon.data.WeatherCodes

/** Icones du widget : vectorielles en couleur, monochromes, ou emojis personnalises. */
object IconKit {

    val KEYS: List<Pair<String, String>> = listOf(
        "sun" to "Soleil",
        "moon" to "Nuit claire",
        "partly_day" to "Éclaircies (jour)",
        "partly_night" to "Éclaircies (nuit)",
        "cloud" to "Nuages",
        "fog" to "Brouillard",
        "drizzle" to "Bruine",
        "rain" to "Pluie",
        "snow" to "Neige",
        "storm" to "Orage"
    )

    val DEFAULT_EMOJIS: Map<String, String> = mapOf(
        "sun" to "☀️",
        "moon" to "🌙",
        "partly_day" to "⛅",
        "partly_night" to "🌙",
        "cloud" to "☁️",
        "fog" to "🌫️",
        "drizzle" to "🌦️",
        "rain" to "🌧️",
        "snow" to "❄️",
        "storm" to "⛈️"
    )

    /** Valeur speciale : icone masquee. */
    const val HIDDEN = "-"

    fun parse(raw: String): Map<String, String> {
        val custom = raw.split("|").mapNotNull {
            val i = it.indexOf('=')
            if (i > 0 && i < it.length - 1) it.substring(0, i) to it.substring(i + 1) else null
        }.toMap()
        return DEFAULT_EMOJIS + custom
    }

    fun serialize(map: Map<String, String>): String =
        map.filter { (k, v) -> v.isNotBlank() && DEFAULT_EMOJIS[k] != v }
            .entries.joinToString("|") { "${it.key}=${it.value}" }

    fun emojiBitmap(ctx: Context, text: String, sizeDp: Int): Bitmap {
        val px = (sizeDp * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(8)
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = px * 0.82f
            textAlign = Paint.Align.CENTER
        }
        val fm = paint.fontMetrics
        val y = px / 2f - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, px / 2f, y, paint)
        return bmp
    }

    fun applyWeather(
        ctx: Context, rv: RemoteViews, viewId: Int, code: Int, isDay: Boolean,
        s: Settings, color: Int, sizeDp: Int, emojis: Map<String, String>
    ) {
        val key = WeatherCodes.key(code, isDay)
        when (s.iconStyle) {
            IconStyle.COLOR -> {
                rv.setImageViewResource(viewId, WeatherCodes.iconForKey(key))
                rv.setInt(viewId, "setColorFilter", 0)
            }
            IconStyle.MONO -> {
                rv.setImageViewResource(viewId, WeatherCodes.iconForKey(key))
                rv.setInt(viewId, "setColorFilter", color)
            }
            IconStyle.EMOJI -> {
                rv.setImageViewBitmap(viewId, emojiBitmap(ctx, emojis[key] ?: DEFAULT_EMOJIS.getValue(key), sizeDp))
                rv.setInt(viewId, "setColorFilter", 0)
            }
        }
    }

    /** Icone de la date ou de la ville : vecteur par defaut, emoji personnalise, ou masquee. Retourne false si masquee. */
    fun applySmall(ctx: Context, rv: RemoteViews, viewId: Int, value: String, defaultRes: Int, color: Int, sizeDp: Int): Boolean {
        return when {
            value == HIDDEN -> {
                rv.setViewVisibility(viewId, View.GONE)
                false
            }
            value.isBlank() -> {
                rv.setImageViewResource(viewId, defaultRes)
                rv.setInt(viewId, "setColorFilter", color)
                true
            }
            else -> {
                rv.setImageViewBitmap(viewId, emojiBitmap(ctx, value, sizeDp))
                rv.setInt(viewId, "setColorFilter", 0)
                true
            }
        }
    }
}
