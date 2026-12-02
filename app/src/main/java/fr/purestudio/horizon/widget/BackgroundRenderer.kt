package fr.purestudio.horizon.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import fr.purestudio.horizon.data.BgMode
import fr.purestudio.horizon.data.PreviewCondition
import fr.purestudio.horizon.data.Settings
import fr.purestudio.horizon.data.Sky
import fr.purestudio.horizon.data.Weather
import fr.purestudio.horizon.data.WeatherCodes
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

/** Scene visuelle resolue : palette + decorations. */
data class Scene(
    val colors: IntArray,
    val stars: Int = 0,
    val mountains: Boolean = false,
    val sunGlow: Boolean = false,
    val rain: Boolean = false,
    val snow: Boolean = false,
    val lightning: Boolean = false,
    val fog: Boolean = false,
    val lightText: Boolean = true,
    val isDay: Boolean = false,
    val sunPos: Pair<Float, Float>? = null,
    val clouds: Boolean = false,
    val aurora: Boolean = false,
    val halo: Boolean = false
)

object BackgroundRenderer {

    private fun c(hex: String) = Color.parseColor(hex)

    val NIGHT_CLEAR = intArrayOf(c("#0A1128"), c("#13244F"), c("#1E3A75"))
    val NIGHT_CLOUDY = intArrayOf(c("#10141E"), c("#1E2738"), c("#2D394F"))
    val DAY_CLEAR = intArrayOf(c("#1A64D0"), c("#4594E6"), c("#86C3F3"))
    val DAY_CLOUDY = intArrayOf(c("#53677F"), c("#7B8FA6"), c("#AEBDCC"))
    val RAIN = intArrayOf(c("#26323F"), c("#3D4D60"), c("#5D7088"))
    val SNOW = intArrayOf(c("#6F87A3"), c("#99AEC6"), c("#CCD9E7"))
    val STORM = intArrayOf(c("#151223"), c("#2A2342"), c("#463B63"))
    val FOG = intArrayOf(c("#5F6A7A"), c("#8C97A5"), c("#BCC4CE"))
    val TWILIGHT = intArrayOf(c("#26306E"), c("#B9557C"), c("#F5A05A"))
    val AURORA_SKY = intArrayOf(c("#040A18"), c("#08182B"), c("#0C2633"))
    val HALO_SKY = intArrayOf(c("#0A0F1F"), c("#0E1430"), c("#12183A"))
    val DARK = intArrayOf(c("#1E1F24"), c("#17181C"), c("#111215"))
    val LIGHT = intArrayOf(c("#FFFFFF"), c("#F7F8FA"), c("#EEF1F5"))
    val AMOLED = intArrayOf(Color.BLACK, Color.BLACK, Color.BLACK)
    val GLASS = intArrayOf(c("#66FFFFFF"), c("#40FFFFFF"), c("#2EFFFFFF"))
    val ORANGE = intArrayOf(c("#F07A3C"), c("#E46A2E"), c("#B84E1C"))

    fun materialYou(ctx: Context): IntArray =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) intArrayOf(
            ctx.getColor(android.R.color.system_accent1_700),
            ctx.getColor(android.R.color.system_accent1_800),
            ctx.getColor(android.R.color.system_neutral1_900)
        ) else DARK

    /** Palette d'un mode de fond (utilisee aussi pour les pastilles des reglages). */
    fun swatch(ctx: Context, mode: BgMode): IntArray = when (mode) {
        BgMode.DYNAMIC -> intArrayOf(DAY_CLEAR[0], NIGHT_CLEAR[1], TWILIGHT[2])
        BgMode.DARK -> DARK
        BgMode.LIGHT -> intArrayOf(c("#FFFFFF"), c("#E9EDF2"), c("#D9DFE7"))
        BgMode.AMOLED -> AMOLED
        BgMode.GLASS -> intArrayOf(c("#C9D6E8"), c("#AFC0D8"), c("#93A9C7"))
        BgMode.NIGHT -> NIGHT_CLEAR
        BgMode.SUNSET -> TWILIGHT
        BgMode.ORANGE -> ORANGE
        BgMode.MATERIAL_YOU -> materialYou(ctx)
        BgMode.HOURS -> intArrayOf(DAY_CLEAR[1], TWILIGHT[1], NIGHT_CLEAR[1])
        BgMode.AURORA -> intArrayOf(AURORA_SKY[0], Color.rgb(60, 200, 150), AURORA_SKY[2])
        BgMode.HALO -> intArrayOf(Color.rgb(59, 108, 255), Color.rgb(138, 77, 255), HALO_SKY[2])
    }

    fun resolve(ctx: Context, s: Settings, w: Weather?, preview: PreviewCondition = PreviewCondition.CURRENT): Scene {
        return when (s.bgMode) {
            BgMode.DARK -> Scene(DARK)
            BgMode.LIGHT -> Scene(LIGHT, lightText = false)
            BgMode.AMOLED -> Scene(AMOLED)
            BgMode.GLASS -> Scene(GLASS)
            BgMode.ORANGE -> Scene(ORANGE)
            BgMode.MATERIAL_YOU -> Scene(materialYou(ctx), mountains = true)
            BgMode.DYNAMIC -> dynamicScene(w, preview)
            BgMode.NIGHT, BgMode.SUNSET, BgMode.HOURS, BgMode.AURORA, BgMode.HALO -> dynamicScene(w, preview)
        }
    }

    private fun dynamicScene(w: Weather?, preview: PreviewCondition): Scene {
        val isDay: Boolean
        val twi: Float
        val sky: Sky
        var progress: Float? = null
        if (preview != PreviewCondition.CURRENT) {
            isDay = preview != PreviewCondition.CLEAR_NIGHT
            twi = if (preview == PreviewCondition.TWILIGHT) 1f else 0f
            sky = WeatherCodes.sky(WeatherCodes.codeFor(preview))
            progress = if (preview == PreviewCondition.TWILIGHT) 0.97f else if (isDay) 0.7f else null
        } else if (w != null) {
            isDay = w.isDayNow()
            twi = w.twilightFactor()
            sky = WeatherCodes.sky(w.currentCode())
            progress = w.sunProgress()
        } else {
            val h = java.time.LocalTime.now().hour
            isDay = h in 8..18
            twi = 0f
            sky = Sky.CLEAR
        }
        // Le soleil suit sa course reelle dans le ciel
        val sunPos = progress?.let { p ->
            Pair(0.12f + 0.76f * p, 0.52f - 0.44f * kotlin.math.sin(Math.PI * p).toFloat())
        }
        return when (sky) {
            Sky.CLEAR, Sky.PARTLY -> {
                val clear = sky == Sky.CLEAR
                val base = if (isDay) (if (clear) DAY_CLEAR else blend(DAY_CLEAR, DAY_CLOUDY))
                else (if (clear) NIGHT_CLEAR else blend(NIGHT_CLEAR, NIGHT_CLOUDY))
                val colors = IntArray(3) { mix(base[it], TWILIGHT[it], twi * 0.92f) }
                val stars = if (isDay) (if (twi > 0.6f) 10 else 0) else ((if (clear) 70 else 30) * (1f - twi * 0.7f)).toInt()
                Scene(colors, stars = stars, mountains = true, sunGlow = isDay, isDay = isDay, sunPos = sunPos, clouds = !clear)
            }
            Sky.CLOUDY -> Scene(if (isDay) DAY_CLOUDY else NIGHT_CLOUDY, stars = if (isDay) 0 else 8, mountains = true, isDay = isDay, clouds = true)
            Sky.FOG -> Scene(if (isDay) FOG else NIGHT_CLOUDY, mountains = true, fog = true, isDay = isDay, clouds = true)
            Sky.DRIZZLE, Sky.RAIN -> Scene(if (isDay) RAIN else darken(RAIN, 0.6f), mountains = true, rain = true, isDay = isDay)
            Sky.SNOW -> Scene(if (isDay) SNOW else darken(SNOW, 0.45f), mountains = true, snow = true, isDay = isDay)
            Sky.STORM -> Scene(STORM, mountains = true, rain = true, lightning = true, isDay = isDay)
        }
    }

    /**
     * Calque anime (3 images fondues en boucle) : etoiles qui scintillent, pluie, neige, nuages, eclairs.
     * Retourne null s'il n'y a rien a animer.
     */
    fun renderFx(ctx: Context, scene: Scene, s: Settings, widthDp: Int, heightDp: Int, frame: Int): Bitmap? {
        if (!(scene.stars > 0 || scene.rain || scene.snow || scene.clouds || scene.lightning || scene.aurora || scene.halo)) return null
        if (s.opacity <= 0) return null
        val density = ctx.resources.displayMetrics.density
        var w = max(1f, widthDp * density)
        var h = max(1f, heightDp * density)
        val scale = min(1f, sqrt(260_000f / (w * h)))
        w *= scale; h *= scale
        val px = density * scale
        val bw = w.toInt().coerceAtLeast(2)
        val bh = h.toInt().coerceAtLeast(2)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, bw.toFloat(), bh.toFloat())
        val radius = s.cornerRadius * px
        canvas.saveLayerAlpha(rect, (s.opacity.coerceIn(0, 100) * 255 / 100))
        canvas.clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rnd = Random(7)
        val t = frame / 3f

        if (scene.halo) drawHalo(canvas, paint, bw, bh, t)
        if (scene.aurora) drawAurora(canvas, paint, bw, bh, t)

        if (scene.clouds) {
            val drift = t * bw * 0.06f
            repeat(4) { k ->
                val cx = (rnd.nextFloat() * bw + drift * (0.6f + k * 0.3f)) % (bw * 1.2f) - bw * 0.1f
                val cy = bh * (0.12f + rnd.nextFloat() * 0.3f)
                val r = bh * (0.16f + rnd.nextFloat() * 0.14f)
                val a = if (scene.isDay) 46 else 26
                for (dx in listOf(-0.9f, 0f, 0.9f)) {
                    val rr = r * (if (dx == 0f) 1f else 0.72f)
                    val x = cx + dx * r
                    paint.shader = RadialGradient(x, cy, rr, Color.argb(a, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
                    canvas.drawCircle(x, cy, rr, paint)
                }
            }
            paint.shader = null
        }

        if (scene.stars > 0) {
            val count = (scene.stars * (bw * bh) / (500f * 330f)).toInt().coerceIn(8, 120)
            repeat(count) {
                val x = rnd.nextFloat() * bw
                val y = rnd.nextFloat() * bh * 0.5f
                val r = (0.4f + rnd.nextFloat() * 0.8f) * px
                val phase = rnd.nextFloat()
                val tw = 0.5f + 0.5f * kotlin.math.sin(2 * Math.PI * (t + phase)).toFloat()
                paint.color = Color.argb((40 + 200 * tw).toInt().coerceIn(0, 255), 255, 255, 255)
                canvas.drawCircle(x, y, r * (0.8f + 0.4f * tw), paint)
            }
            // une etoile filante de temps en temps
            if (frame == 1 && scene.stars > 30) {
                val x0 = bw * 0.62f
                val y0 = bh * 0.1f
                paint.shader = LinearGradient(x0, y0, x0 + bw * 0.12f, y0 + bh * 0.1f, Color.argb(0, 255, 255, 255), Color.argb(200, 255, 255, 255), Shader.TileMode.CLAMP)
                paint.strokeWidth = 1.2f * px
                canvas.drawLine(x0, y0, x0 + bw * 0.12f, y0 + bh * 0.1f, paint)
                paint.shader = null
            }
        }

        if (scene.rain) {
            paint.strokeWidth = 1.3f * px
            paint.strokeCap = Paint.Cap.ROUND
            val count = (60 * (bw * bh) / (500f * 330f)).toInt().coerceIn(15, 110)
            repeat(count) {
                val x = rnd.nextFloat() * bw
                val y = (rnd.nextFloat() * bh + t * bh) % bh
                val len = (8 + rnd.nextFloat() * 10) * px
                paint.color = Color.argb(50 + rnd.nextInt(60), 200, 225, 255)
                canvas.drawLine(x, y, x - len * 0.3f, y + len, paint)
            }
        }

        if (scene.snow) {
            val count = (70 * (bw * bh) / (500f * 330f)).toInt().coerceIn(15, 130)
            repeat(count) {
                val sway = kotlin.math.sin(2 * Math.PI * (t + rnd.nextFloat())).toFloat() * 4 * px
                val x = rnd.nextFloat() * bw + sway
                val y = (rnd.nextFloat() * bh + t * bh * 0.45f) % bh
                paint.color = Color.argb(90 + rnd.nextInt(120), 255, 255, 255)
                canvas.drawCircle(x, y, (0.8f + rnd.nextFloat() * 1.8f) * px, paint)
            }
        }

        if (scene.lightning && frame == 1) {
            paint.color = Color.argb(46, 255, 255, 255)
            canvas.drawRect(rect, paint)
            val p = Path()
            val x0 = bw * 0.7f
            p.moveTo(x0, 0f)
            p.lineTo(x0 - 14 * px, bh * 0.18f)
            p.lineTo(x0 - 4 * px, bh * 0.18f)
            p.lineTo(x0 - 18 * px, bh * 0.38f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f * px
            paint.color = Color.argb(220, 255, 240, 180)
            canvas.drawPath(p, paint)
            paint.style = Paint.Style.FILL
        }
        canvas.restore()
        return bmp
    }

    private fun blend(a: IntArray, b: IntArray): IntArray = IntArray(a.size) { mix(a[it], b[it], 0.45f) }
    private fun darken(a: IntArray, f: Float): IntArray = IntArray(a.size) { mix(a[it], Color.BLACK, 1f - f) }

    fun mix(a: Int, b: Int, t: Float): Int = Color.argb(
        (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t).toInt(),
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
    )

    /**
     * Dessine le fond du widget a la taille reelle (coins arrondis, opacite, decor).
     */
    fun render(ctx: Context, scene: Scene, s: Settings, widthDp: Int, heightDp: Int, animated: Boolean = false): Bitmap {
        val density = ctx.resources.displayMetrics.density
        var w = max(1f, widthDp * density)
        var h = max(1f, heightDp * density)
        val maxPixels = 900_000f
        val scale = min(1f, sqrt(maxPixels / (w * h)))
        w *= scale; h *= scale
        val px = density * scale
        val bw = w.toInt().coerceAtLeast(2)
        val bh = h.toInt().coerceAtLeast(2)
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val rect = RectF(0f, 0f, bw.toFloat(), bh.toFloat())
        val radius = s.cornerRadius * px
        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }

        val alpha = (s.opacity.coerceIn(0, 100) * 255 / 100)
        if (alpha == 0) return bmp

        canvas.saveLayerAlpha(rect, alpha)
        canvas.clipPath(clip)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, bh.toFloat(), scene.colors, floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(rect, paint)
        paint.shader = null

        val rnd = Random(42)

        if (scene.sunGlow) {
            val cx = bw * (scene.sunPos?.first ?: 0.82f)
            val cy = bh * (scene.sunPos?.second ?: 0.12f)
            val r = max(bw, bh) * 0.5f
            paint.shader = RadialGradient(cx, cy, r, intArrayOf(Color.argb(150, 255, 236, 170), Color.argb(0, 255, 236, 170)), null, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, r, paint)
            paint.shader = RadialGradient(cx, cy, 12 * px, intArrayOf(Color.argb(150, 255, 244, 200), Color.argb(70, 255, 236, 170), Color.argb(0, 255, 236, 170)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, 12 * px, paint)
            paint.shader = null
        }

        if (scene.halo && !animated) drawHalo(canvas, paint, bw, bh, 0f)
        if (scene.aurora && !animated) drawAurora(canvas, paint, bw, bh, 0f)

        if (scene.stars > 0 && !animated) {
            val count = (scene.stars * (bw * bh) / (900f * 600f)).toInt().coerceIn(6, 140)
            repeat(count) {
                val x = rnd.nextFloat() * bw
                val y = rnd.nextFloat() * bh * 0.5f
                val r = (0.35f + rnd.nextFloat() * 0.75f) * px
                paint.color = Color.argb(70 + rnd.nextInt(140), 255, 255, 255)
                canvas.drawCircle(x, y, r, paint)
            }
            // quelques etoiles scintillantes
            repeat(3) {
                val x = rnd.nextFloat() * bw
                val y = rnd.nextFloat() * bh * 0.4f
                drawSparkle(canvas, paint, x, y, (3f + rnd.nextFloat() * 2f) * px, Color.argb(200, 255, 255, 255))
            }
        }

        if (scene.mountains) when (s.scenery) {
            fr.purestudio.horizon.data.Scenery.MOUNTAINS -> drawMountains(canvas, paint, bw.toFloat(), bh.toFloat(), scene.colors.last(), px)
            fr.purestudio.horizon.data.Scenery.SEA -> drawSea(canvas, paint, bw.toFloat(), bh.toFloat(), scene, px)
            fr.purestudio.horizon.data.Scenery.CITY -> drawCity(canvas, paint, bw.toFloat(), bh.toFloat(), scene, px)
            fr.purestudio.horizon.data.Scenery.NONE -> {}
        }

        if (scene.fog) {
            for (i in 0 until 4) {
                val y = bh * (0.45f + i * 0.14f)
                paint.shader = LinearGradient(0f, y - 20 * px, 0f, y + 20 * px,
                    intArrayOf(Color.argb(0, 255, 255, 255), Color.argb(70, 255, 255, 255), Color.argb(0, 255, 255, 255)),
                    null, Shader.TileMode.CLAMP)
                canvas.drawRect(0f, y - 20 * px, bw.toFloat(), y + 20 * px, paint)
            }
            paint.shader = null
        }

        if (scene.rain && !animated) {
            paint.strokeWidth = 1.4f * px
            paint.strokeCap = Paint.Cap.ROUND
            val count = (60 * (bw * bh) / (900f * 600f)).toInt().coerceIn(15, 110)
            repeat(count) {
                val x = rnd.nextFloat() * bw
                val y = rnd.nextFloat() * bh
                val len = (8 + rnd.nextFloat() * 10) * px
                paint.color = Color.argb(40 + rnd.nextInt(50), 200, 225, 255)
                canvas.drawLine(x, y, x - len * 0.3f, y + len, paint)
            }
        }

        if (scene.snow && !animated) {
            val count = (70 * (bw * bh) / (900f * 600f)).toInt().coerceIn(15, 130)
            repeat(count) {
                paint.color = Color.argb(90 + rnd.nextInt(120), 255, 255, 255)
                canvas.drawCircle(rnd.nextFloat() * bw, rnd.nextFloat() * bh, (1f + rnd.nextFloat() * 2.2f) * px, paint)
            }
        }

        if (scene.lightning && !animated) {
            val p = Path()
            val x0 = bw * 0.7f
            p.moveTo(x0, 0f)
            p.lineTo(x0 - 14 * px, bh * 0.18f)
            p.lineTo(x0 - 4 * px, bh * 0.18f)
            p.lineTo(x0 - 18 * px, bh * 0.38f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f * px
            paint.color = Color.argb(150, 255, 240, 180)
            canvas.drawPath(p, paint)
            paint.style = Paint.Style.FILL
        }

        // reflet "verre" en haut
        paint.shader = LinearGradient(0f, 0f, 0f, bh * 0.35f, Color.argb(28, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        canvas.drawRect(rect, paint)
        paint.shader = null

        canvas.restore()

        // liseré
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f * px
        paint.color = if (scene.lightText) Color.argb(70, 140, 180, 255) else Color.argb(30, 0, 0, 0)
        paint.alpha = (Color.alpha(paint.color) * s.opacity / 100)
        val inset = paint.strokeWidth / 2
        canvas.drawRoundRect(RectF(inset, inset, bw - inset, bh - inset), radius, radius, paint)
        return bmp
    }

    /** Voiles d'aurore : trois rideaux verticaux qui ondulent lentement. */
    private fun drawAurora(canvas: Canvas, paint: Paint, bw: Int, bh: Int, t: Float) {
        val cols = intArrayOf(Color.rgb(90, 255, 170), Color.rgb(80, 210, 255), Color.rgb(170, 120, 255))
        val step = (bw / 160f).coerceAtLeast(2f)
        val tau = (2 * Math.PI).toFloat()
        for (b in 0 until 3) {
            var x = 0f
            while (x < bw) {
                val u = x / bw
                val wave = kotlin.math.sin(tau * (u * (1.2f + b * 0.5f) + t + b * 0.33f))
                val y0 = bh * (0.05f + 0.07f * b) + bh * 0.06f * wave
                val h = bh * (0.28f + 0.09f * kotlin.math.sin(tau * (u * 2.3f + b * 0.2f - t)))
                val a = (34 + 26 * kotlin.math.sin(tau * (u * 3.1f + t + b * 0.5f))).toInt().coerceIn(6, 70)
                val col = cols[b]
                paint.shader = LinearGradient(
                    x, y0, x, y0 + h,
                    intArrayOf(Color.argb(0, 0, 0, 0), Color.argb(a, Color.red(col), Color.green(col), Color.blue(col)), Color.argb(0, 0, 0, 0)),
                    floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP
                )
                canvas.drawRect(x, y0, x + step + 0.5f, y0 + h, paint)
                x += step
            }
        }
        paint.shader = null
    }

    /** Halos : trois taches de lumiere diffuses qui derivent tres lentement. */
    private fun drawHalo(canvas: Canvas, paint: Paint, bw: Int, bh: Int, t: Float) {
        val xs = floatArrayOf(0.2f, 0.8f, 0.55f)
        val ys = floatArrayOf(0.25f, 0.35f, 0.95f)
        val cols = intArrayOf(Color.rgb(59, 108, 255), Color.rgb(138, 77, 255), Color.rgb(228, 106, 46))
        val alphas = intArrayOf(105, 85, 60)
        val tau = (2 * Math.PI).toFloat()
        val r = max(bw, bh) * 0.55f
        for (i in 0 until 3) {
            val cx = bw * (xs[i] + 0.07f * kotlin.math.cos(tau * (t + i / 3f)))
            val cy = bh * (ys[i] + 0.10f * kotlin.math.sin(tau * (t + i / 3f)))
            val col = cols[i]
            paint.shader = RadialGradient(
                cx, cy, r,
                Color.argb(alphas[i], Color.red(col), Color.green(col), Color.blue(col)),
                Color.argb(0, Color.red(col), Color.green(col), Color.blue(col)), Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, bw.toFloat(), bh.toFloat(), paint)
        }
        paint.shader = null
    }

    /** Bord de mer : horizon, eau plus sombre que le ciel, reflet du soleil ou de la lune. */
    private fun drawSea(canvas: Canvas, paint: Paint, w: Float, h: Float, scene: Scene, px: Float) {
        val base = scene.colors.last()
        val hy = h * 0.68f
        paint.shader = LinearGradient(0f, hy, 0f, h, mix(base, Color.BLACK, 0.28f), mix(base, Color.BLACK, 0.62f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, hy, w, h, paint)
        paint.shader = null
        // ligne d'horizon
        paint.color = Color.argb(46, 255, 255, 255)
        canvas.drawRect(0f, hy, w, hy + 1f * px, paint)
        // reflet
        val rx = w * (scene.sunPos?.first ?: 0.78f)
        val rnd = Random(3)
        val warm = scene.isDay
        var y = hy + 4 * px
        var k = 0
        while (y < h) {
            val t = (y - hy) / (h - hy)
            val half = (10 + 46 * t) * px * (0.6f + rnd.nextFloat() * 0.6f)
            paint.color = if (warm) Color.argb((70 * (1 - t * 0.6f)).toInt(), 255, 232, 170) else Color.argb((52 * (1 - t * 0.6f)).toInt(), 235, 240, 255)
            canvas.drawRoundRect(RectF(rx - half, y, rx + half, y + 1.6f * px), px, px, paint)
            y += (5 + k * 0.6f) * px
            k++
        }
        // quelques vaguelettes
        paint.color = Color.argb(22, 255, 255, 255)
        repeat(9) {
            val x = rnd.nextFloat() * w
            val yy = hy + (0.15f + rnd.nextFloat() * 0.8f) * (h - hy)
            val len = (14 + rnd.nextFloat() * 26) * px
            canvas.drawRoundRect(RectF(x, yy, x + len, yy + 1.2f * px), px, px, paint)
        }
    }

    /** Ville : deux plans d'immeubles, fenetres allumees la nuit. */
    private fun drawCity(canvas: Canvas, paint: Paint, w: Float, h: Float, scene: Scene, px: Float) {
        val base = scene.colors.last()
        val rnd = Random(11)
        // arriere-plan
        paint.color = mix(base, Color.BLACK, 0.36f)
        paint.alpha = 175
        var x = -6 * px
        while (x < w) {
            val bw2 = (16 + rnd.nextFloat() * 26) * px
            val bh2 = h * (0.16f + rnd.nextFloat() * 0.22f)
            canvas.drawRect(x, h - bh2, x + bw2, h, paint)
            x += bw2 + rnd.nextFloat() * 5 * px
        }
        // premier plan
        x = -4 * px
        while (x < w) {
            val bw2 = (18 + rnd.nextFloat() * 30) * px
            val bh2 = h * (0.08f + rnd.nextFloat() * 0.2f)
            paint.color = mix(base, Color.BLACK, 0.64f)
            paint.alpha = 235
            canvas.drawRect(x, h - bh2, x + bw2, h, paint)
            if (rnd.nextFloat() < 0.25f) canvas.drawRect(x + bw2 * 0.45f, h - bh2 - 7 * px, x + bw2 * 0.55f, h - bh2, paint)
            if (!scene.isDay) {
                val cell = 5 * px
                var wy = h - bh2 + 4 * px
                while (wy < h - 3 * px) {
                    var wx = x + 3.5f * px
                    while (wx < x + bw2 - 4 * px) {
                        if (rnd.nextFloat() < 0.22f) {
                            paint.color = Color.argb(150 + rnd.nextInt(70), 255, 214, 130)
                            canvas.drawRect(wx, wy, wx + 2 * px, wy + 2.4f * px, paint)
                        }
                        wx += cell
                    }
                    wy += cell * 1.2f
                }
            }
            x += bw2 + rnd.nextFloat() * 3 * px
        }
        paint.alpha = 255
    }

    private fun drawSparkle(canvas: Canvas, paint: Paint, x: Float, y: Float, r: Float, color: Int) {
        val p = Path()
        p.moveTo(x, y - r)
        p.quadTo(x, y, x + r, y)
        p.quadTo(x, y, x, y + r)
        p.quadTo(x, y, x - r, y)
        p.quadTo(x, y, x, y - r)
        p.close()
        paint.color = color
        canvas.drawPath(p, paint)
    }

    private fun ridge(w: Float, h: Float, pts: List<Pair<Float, Float>>): Path {
        val p = Path()
        p.moveTo(0f, h)
        p.lineTo(0f, pts.first().second * h)
        for (i in 1 until pts.size) {
            val (x0, y0) = pts[i - 1]
            val (x1, y1) = pts[i]
            val mx = (x0 + x1) / 2 * w
            p.cubicTo(mx, y0 * h, mx, y1 * h, x1 * w, y1 * h)
        }
        p.lineTo(w, h)
        p.close()
        return p
    }

    private fun drawMountains(canvas: Canvas, paint: Paint, w: Float, h: Float, base: Int, px: Float) {
        val back = ridge(w, h, listOf(0f to 0.70f, 0.2f to 0.58f, 0.38f to 0.66f, 0.56f to 0.52f, 0.74f to 0.62f, 0.88f to 0.55f, 1f to 0.63f))
        paint.color = mix(base, Color.BLACK, 0.35f)
        paint.alpha = 170
        canvas.drawPath(back, paint)

        val front = ridge(w, h, listOf(0f to 0.80f, 0.22f to 0.74f, 0.45f to 0.83f, 0.66f to 0.72f, 0.86f to 0.79f, 1f to 0.74f))
        paint.color = mix(base, Color.BLACK, 0.6f)
        paint.alpha = 220
        canvas.drawPath(front, paint)

        // sapins a gauche
        paint.color = mix(base, Color.BLACK, 0.72f)
        paint.alpha = 235
        val treeBase = h * 0.86f
        val trees = listOf(0.035f to 0.36f, 0.075f to 0.27f, 0.11f to 0.2f)
        for ((tx, th) in trees) {
            val cx = tx * w
            val height = th * h
            val width = height * 0.42f
            val t = Path()
            for (k in 0 until 3) {
                val top = treeBase - height + k * height * 0.22f
                val bottom = top + height * 0.42f
                val half = width * (0.45f + k * 0.2f)
                t.moveTo(cx, top)
                t.lineTo(cx + half, bottom)
                t.lineTo(cx - half, bottom)
                t.close()
            }
            t.addRect(cx - 1.5f * px, treeBase - height * 0.12f, cx + 1.5f * px, treeBase + 6 * px, Path.Direction.CW)
            canvas.drawPath(t, paint)
        }
        paint.alpha = 255
    }
}
