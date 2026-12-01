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

    fun lineIcon(key: String): Int = when (key) {
        "sun" -> fr.purestudio.horizon.R.drawable.ic_l_sun
        "moon" -> fr.purestudio.horizon.R.drawable.ic_l_moon
        "partly_day" -> fr.purestudio.horizon.R.drawable.ic_l_partly_day
        "partly_night" -> fr.purestudio.horizon.R.drawable.ic_l_partly_night
        "fog" -> fr.purestudio.horizon.R.drawable.ic_l_fog
        "drizzle" -> fr.purestudio.horizon.R.drawable.ic_l_drizzle
        "rain" -> fr.purestudio.horizon.R.drawable.ic_l_rain
        "snow" -> fr.purestudio.horizon.R.drawable.ic_l_snow
        "storm" -> fr.purestudio.horizon.R.drawable.ic_l_storm
        else -> fr.purestudio.horizon.R.drawable.ic_l_cloud
    }

    /** Icones au choix pour la date et la ville (valeur stockee : "v:nom"). */
    val SMALL: Map<String, Int> = mapOf(
        "v:calendar" to fr.purestudio.horizon.R.drawable.ic_s_calendar,
        "v:clock" to fr.purestudio.horizon.R.drawable.ic_s_clock,
        "v:sun" to fr.purestudio.horizon.R.drawable.ic_s_sun,
        "v:pin" to fr.purestudio.horizon.R.drawable.ic_s_pin,
        "v:home" to fr.purestudio.horizon.R.drawable.ic_s_home,
        "v:globe" to fr.purestudio.horizon.R.drawable.ic_s_globe,
        "v:nav" to fr.purestudio.horizon.R.drawable.ic_s_nav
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

    /** Icone vectorielle rendue a la taille et a la couleur voulues. */
    fun tintedBitmap(ctx: Context, res: Int, sizeDp: Int, color: Int): Bitmap {
        val px = (sizeDp * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(8)
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val d = androidx.core.content.ContextCompat.getDrawable(ctx, res)?.mutate() ?: return bmp
        d.setTint(color)
        d.setBounds(0, 0, px, px)
        d.draw(Canvas(bmp))
        return bmp
    }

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

    /** Lune dessinee selon sa phase reelle (hemisphere nord). */
    fun moonBitmap(ctx: Context, sizeDp: Int, phase: Double): Bitmap {
        val px = (sizeDp * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(8)
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val c = px / 2f
        val r = px * 0.40f
        // face sombre
        paint.color = android.graphics.Color.argb(70, 255, 255, 255)
        canvas.drawCircle(c, c, r, paint)
        // face eclairee
        val waxing = phase < 0.5
        val k = kotlin.math.cos(2 * Math.PI * phase).toFloat() // 1 = nouvelle, -1 = pleine
        val oval = android.graphics.RectF(c - r, c - r, c + r, c + r)
        val half = android.graphics.Path().apply {
            addArc(oval, if (waxing) -90f else 90f, 180f)
            close()
        }
        val ellipse = android.graphics.Path().apply {
            addOval(android.graphics.RectF(c - r * kotlin.math.abs(k), c - r, c + r * kotlin.math.abs(k), c + r), android.graphics.Path.Direction.CW)
        }
        val lit = android.graphics.Path()
        lit.op(half, ellipse, if (k > 0) android.graphics.Path.Op.DIFFERENCE else android.graphics.Path.Op.UNION)
        paint.color = android.graphics.Color.parseColor("#FFD15C")
        canvas.drawPath(lit, paint)
        // lisere
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = px * 0.02f
        paint.color = android.graphics.Color.argb(120, 255, 220, 140)
        canvas.drawCircle(c, c, r, paint)
        return bmp
    }

    fun applyWeather(
        ctx: Context, rv: RemoteViews, viewId: Int, code: Int, isDay: Boolean,
        s: Settings, color: Int, sizeDp: Int, emojis: Map<String, String>
    ) {
        val key = WeatherCodes.key(code, isDay)
        when (s.iconStyle) {
            IconStyle.COLOR -> {
                if (key == "moon" && s.realMoon && sizeDp >= 30) {
                    rv.setImageViewBitmap(viewId, moonBitmap(ctx, sizeDp, fr.purestudio.horizon.data.Insights.moonPhase()))
                } else {
                    rv.setImageViewResource(viewId, WeatherCodes.iconForKey(key))
                }
                rv.setInt(viewId, "setColorFilter", 0)
            }
            IconStyle.MONO -> {
                rv.setImageViewResource(viewId, WeatherCodes.iconForKey(key))
                rv.setInt(viewId, "setColorFilter", color)
            }
            IconStyle.LINE -> {
                rv.setImageViewResource(viewId, lineIcon(key))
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
            value.isBlank() || SMALL.containsKey(value) -> {
                rv.setImageViewResource(viewId, SMALL[value] ?: defaultRes)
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
