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

    /** Lune realiste (relief, mers, halo) dessinee selon sa phase reelle (hemisphere nord). */
    fun moonBitmap(ctx: Context, sizeDp: Int, phase: Double): Bitmap {
        val px = (sizeDp * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(12)
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val c = px / 2f
        val r = px * 0.36f
        fun G(a: Int, r: Int, g: Int, b: Int): Int = android.graphics.Color.argb(a, r, g, b)
        // halo doux
        paint.shader = android.graphics.RadialGradient(
            c, c, px * 0.5f,
            intArrayOf(G(70, 255, 244, 214), G(28, 255, 244, 214), G(0, 255, 244, 214)),
            floatArrayOf(0.6f, 0.8f, 1f), android.graphics.Shader.TileMode.CLAMP
        )
        canvas.drawCircle(c, c, px * 0.5f, paint)
        paint.shader = null
        // face sombre (lumiere cendree)
        paint.color = G(95, 120, 132, 160)
        canvas.drawCircle(c, c, r, paint)
        // contour de la partie eclairee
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
        canvas.save()
        canvas.clipPath(lit)
        // surface : clair au centre, plus sombre vers le bord
        paint.shader = android.graphics.RadialGradient(
            c - r * 0.25f, c - r * 0.3f, r * 1.5f,
            intArrayOf(G(255, 250, 246, 232), G(255, 232, 224, 200), G(255, 190, 180, 152)),
            floatArrayOf(0f, 0.6f, 1f), android.graphics.Shader.TileMode.CLAMP
        )
        canvas.drawCircle(c, c, r, paint)
        paint.shader = null
        // mers lunaires
        paint.color = G(58, 96, 92, 84)
        val seas = arrayOf(
            floatArrayOf(-0.32f, -0.34f, 0.30f, 0.24f), floatArrayOf(0.12f, -0.42f, 0.22f, 0.18f),
            floatArrayOf(0.34f, -0.10f, 0.24f, 0.28f), floatArrayOf(-0.42f, 0.10f, 0.20f, 0.26f),
            floatArrayOf(-0.05f, 0.05f, 0.18f, 0.14f), floatArrayOf(0.18f, 0.40f, 0.26f, 0.16f)
        )
        for (m in seas) canvas.drawOval(c + (m[0] - m[2]) * r, c + (m[1] - m[3]) * r, c + (m[0] + m[2]) * r, c + (m[1] + m[3]) * r, paint)
        // petits crateres clairs
        paint.color = G(70, 255, 255, 255)
        for (m in arrayOf(floatArrayOf(-0.1f, 0.62f, 0.07f), floatArrayOf(0.5f, 0.3f, 0.05f), floatArrayOf(-0.55f, -0.2f, 0.045f))) {
            canvas.drawCircle(c + m[0] * r, c + m[1] * r, m[2] * r, paint)
        }
        canvas.restore()
        return bmp
    }

    fun applyWeather(
        ctx: Context, rv: RemoteViews, viewId: Int, code: Int, isDay: Boolean,
        s: Settings, color: Int, sizeDp: Int, emojis: Map<String, String>
    ) {
        val key = WeatherCodes.key(code, isDay)
        when (s.iconStyle) {
            IconStyle.COLOR -> {
                if (key == "moon" && s.realMoon) {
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
