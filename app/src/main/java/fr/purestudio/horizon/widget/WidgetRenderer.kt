package fr.purestudio.horizon.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.provider.AlarmClock
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import fr.purestudio.horizon.R
import fr.purestudio.horizon.data.ClockTap
import fr.purestudio.horizon.data.ForecastMode
import fr.purestudio.horizon.data.HourFormat
import fr.purestudio.horizon.data.PreviewCondition
import fr.purestudio.horizon.data.Repository
import fr.purestudio.horizon.data.Settings
import fr.purestudio.horizon.data.Units
import fr.purestudio.horizon.data.Weather
import fr.purestudio.horizon.data.WeatherCodes
import fr.purestudio.horizon.data.WeatherTap
import fr.purestudio.horizon.ui.MainActivity
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

enum class WidgetKind(val layout: Int, val defW: Int, val defH: Int, val label: String) {
    SMALL(R.layout.widget_4x1, 330, 80, "4×1"),
    MEDIUM(R.layout.widget_4x2, 330, 170, "4×2"),
    LARGE(R.layout.widget_4x3, 330, 260, "4×3")
}

object WidgetRenderer {

    private val CELLS = listOf(
        intArrayOf(R.id.f0, R.id.f0_label, R.id.f0_icon, R.id.f0_temp),
        intArrayOf(R.id.f1, R.id.f1_label, R.id.f1_icon, R.id.f1_temp),
        intArrayOf(R.id.f2, R.id.f2_label, R.id.f2_icon, R.id.f2_temp),
        intArrayOf(R.id.f3, R.id.f3_label, R.id.f3_icon, R.id.f3_temp),
        intArrayOf(R.id.f4, R.id.f4_label, R.id.f4_icon, R.id.f4_temp),
        intArrayOf(R.id.f5, R.id.f5_label, R.id.f5_icon, R.id.f5_temp),
        intArrayOf(R.id.f6, R.id.f6_label, R.id.f6_icon, R.id.f6_temp)
    )

    private val DARK_TEXT = Color.parseColor("#1B1F27")

    private val ALL_CLOCKS = listOf(R.id.clock, R.id.clock_light, R.id.clock_thin, R.id.clock_cond, R.id.clock_serif, R.id.clock_black)

    private fun clockId(s: Settings): Int = when (s.clockFont) {
        fr.purestudio.horizon.data.ClockFont.MEDIUM -> R.id.clock
        fr.purestudio.horizon.data.ClockFont.LIGHT -> R.id.clock_light
        fr.purestudio.horizon.data.ClockFont.THIN -> R.id.clock_thin
        fr.purestudio.horizon.data.ClockFont.CONDENSED -> R.id.clock_cond
        fr.purestudio.horizon.data.ClockFont.SERIF -> R.id.clock_serif
        fr.purestudio.horizon.data.ClockFont.BLACK -> R.id.clock_black
    }

    private var lastClock = 0f
    private var lastTemp = 0f

    /**
     * Construit le widget. Avant le rendu final, la mise en page est mesuree hors ecran a la taille
     * reelle du widget : si l'heure ou la temperature debordent, elles sont reduites jusqu'a ce que
     * tout tienne (le podometre n'est ainsi jamais ecrase).
     */
    @Synchronized
    fun build(
        ctx: Context,
        kind: WidgetKind,
        s: Settings,
        weather: Weather?,
        widthDp: Int,
        heightDp: Int,
        widgetId: Int = 0,
        preview: PreviewCondition = PreviewCondition.CURRENT,
        interactive: Boolean = true
    ): RemoteViews {
        var clockCap = Float.MAX_VALUE
        var tempCap = Float.MAX_VALUE
        try {
            val density = ctx.resources.displayMetrics.density
            val wPx = (widthDp * density).toInt()
            val hPx = (heightDp * density).toInt()
            for (pass in 0 until 4) {
                val probe = buildPass(ctx, kind, s, weather, widthDp, heightDp, 0, preview, interactive, clockCap, tempCap, true)
                val root = probe.apply(ctx, android.widget.FrameLayout(ctx))
                root.measure(
                    View.MeasureSpec.makeMeasureSpec(wPx, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(hPx, View.MeasureSpec.EXACTLY)
                )
                root.layout(0, 0, wPx, hPx)
                val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                val clock = root.findViewById<View>(R.id.clock) ?: break
                val column = clock.parent as? View ?: break
                val row = (if (kind == WidgetKind.SMALL) root else column.parent as? View) ?: break
                val avail = (row.height - row.paddingTop - row.paddingBottom).toFloat()
                // colonne de gauche : heure (+ podometre en 4x3, + date en 4x1)
                var needed = 0f
                (column as? android.view.ViewGroup)?.let { g ->
                    for (k in 0 until g.childCount) {
                        val c = g.getChildAt(k)
                        if (c.visibility == View.GONE) continue
                        c.measure(free, free)
                        val lp = c.layoutParams as? android.view.ViewGroup.MarginLayoutParams
                        needed += c.measuredHeight + (lp?.topMargin ?: 0) + (lp?.bottomMargin ?: 0)
                    }
                }
                val overClock = (needed - avail) / density
                // bloc meteo a droite
                var overTemp = 0f
                root.findViewById<View>(R.id.weather_area)?.let { wa ->
                    wa.measure(free, free)
                    overTemp = (wa.measuredHeight - avail) / density
                }
                if (overClock <= 0.5f && overTemp <= 0.5f) break
                if (overClock > 0.5f) clockCap = (lastClock - overClock / 1.15f - 1f).coerceAtLeast(14f)
                if (overTemp > 0.5f) tempCap = (lastTemp - overTemp / 1.15f - 1f).coerceAtLeast(14f)
            }
        } catch (t: Throwable) {
            android.util.Log.w("Horizon", "Mesure hors ecran impossible, tailles estimees", t)
        }
        return buildPass(ctx, kind, s, weather, widthDp, heightDp, widgetId, preview, interactive, clockCap, tempCap, false)
    }

    private fun buildPass(
        ctx: Context,
        kind: WidgetKind,
        s: Settings,
        weather: Weather?,
        widthDp: Int,
        heightDp: Int,
        widgetId: Int,
        preview: PreviewCondition,
        interactive: Boolean,
        clockCap: Float,
        tempCap: Float,
        probe: Boolean
    ): RemoteViews {
        val rv = RemoteViews(ctx.packageName, kind.layout)
        val forecastOn = s.forecastMode != ForecastMode.HIDDEN && when (kind) {
            WidgetKind.LARGE -> true
            WidgetKind.MEDIUM -> true
            WidgetKind.SMALL -> false
        }
        val scene = BackgroundRenderer.resolve(ctx, s, weather, preview)
        val frames = if (s.animate && !probe) (0..2).mapNotNull { BackgroundRenderer.renderFx(ctx, scene, s, widthDp, heightDp, it) } else emptyList()
        val animated = frames.size == 3
        if (!probe) rv.setImageViewBitmap(R.id.bg, BackgroundRenderer.render(ctx, scene, s, widthDp, heightDp, animated))
        vis(rv, R.id.fx, animated)
        if (animated) listOf(R.id.fx0, R.id.fx1, R.id.fx2).forEachIndexed { i, id -> rv.setImageViewBitmap(id, frames[i]) }

        val primary = if (s.autoTextColor) (if (scene.lightText) Color.WHITE else DARK_TEXT) else s.textColor
        val lightPills = !scene.lightText && s.autoTextColor || (!s.autoTextColor && isDark(s.textColor))

        // ---------- Tailles ----------
        val f = when (kind) {
            WidgetKind.SMALL -> floatArrayOf(0.7f, 0.8f, 0.8f, 0.68f)
            WidgetKind.MEDIUM -> if (forecastOn) floatArrayOf(0.8f, 0.9f, 0.9f, 0.8f) else floatArrayOf(0.9f, 0.93f, 0.93f, 0.86f)
            WidgetKind.LARGE -> floatArrayOf(1f, 1f, 1f, 1f)
        }
        // ---- Adaptation a la taille reelle du widget (evite l'heure coupee) ----
        val steps0 = Repository.stepsToday(ctx)
        val stepsShown = s.showSteps && (steps0 != null || !interactive)
        val headerH = if (s.showDate || s.showCity || kind == WidgetKind.MEDIUM) 20f else 0f
        val mainH: Float = when (kind) {
            WidgetKind.LARGE -> heightDp - 26f - headerH -
                    (if (s.showDetails) 16f else 0f) -
                    (if (!forecastOn) 0f else if (s.forecastMode == ForecastMode.DAILY || s.forecastMode == ForecastMode.DAYS5 || rainLineNeeded(s, weather)) 122f else 104f)
            WidgetKind.MEDIUM -> heightDp - 22f - headerH - (if (forecastOn) 66f else 0f)
            WidgetKind.SMALL -> heightDp - 8f - (if (s.showDate || s.showCity) 16f else 0f)
        }
        val clockColumnH = mainH - (if (kind == WidgetKind.LARGE && stepsShown) (s.stepsSize * 1.25f + 22f) else 0f)
        val chars = if (s.showSeconds) 4.0f else 2.75f
        val clockByHeight = clockColumnH / 1.2f
        val clockByWidth = widthDp * 0.52f / chars
        val clockSize = minOf(s.clockSize * f[0] * (if (s.showSeconds) 0.78f else 1f), clockByHeight, clockByWidth, clockCap).coerceAtLeast(14f)
        lastClock = clockSize
        val tempExtra = (if (s.showMinMax) 17f else 0f) + (if (kind == WidgetKind.LARGE && s.showCondition) 15f else 0f)
        val tempSize = minOf(s.tempSize * f[3], (mainH - (if (kind == WidgetKind.SMALL) 14f else tempExtra)) / 1.2f, widthDp * 0.2f, tempCap).coerceAtLeast(14f)
        lastTemp = tempSize
        ALL_CLOCKS.forEach { vis(rv, it, it == clockId(s)) }
        sp(rv, clockId(s), clockSize)
        sp(rv, R.id.date, s.dateSize * f[1])
        sp(rv, R.id.location, s.citySize * f[2])
        sp(rv, R.id.temp, tempSize)
        sp(rv, R.id.minmax, (tempSize * 0.4f).coerceIn(11f, 20f))
        sp(rv, R.id.steps, s.stepsSize * (if (kind == WidgetKind.LARGE) 1f else 0.82f))

        // ---------- Couleurs ----------
        listOf(
            clockId(s), R.id.date, R.id.location, R.id.temp, R.id.minmax, R.id.condition,
            R.id.details, R.id.steps, R.id.settings_btn
        ).forEach { rv.setTextColor(it, primary) }
        val emojis = IconKit.parse(s.customEmojis)
        rv.setInt(R.id.steps_box, "setBackgroundResource", if (lightPills) R.drawable.pill_light else R.drawable.pill_dark)
        val stepsScale = if (kind == WidgetKind.LARGE) 1f else 0.82f
        rv.setImageViewBitmap(
            R.id.steps_icon,
            IconKit.tintedBitmap(ctx, R.drawable.ic_s_steps, (s.stepsSize * stepsScale * 1.25f).toInt().coerceAtLeast(8), if (s.stepsColor != 0) s.stepsColor else primary)
        )

        // ---------- Heure & date ----------
        val sec = if (s.showSeconds) ":ss" else ""
        val f12 = "h:mm$sec"
        val f24 = "HH:mm$sec"
        when (s.hourFormat) {
            HourFormat.AUTO -> { cs(rv, clockId(s), "setFormat12Hour", f12); cs(rv, clockId(s), "setFormat24Hour", f24) }
            HourFormat.H24 -> { cs(rv, clockId(s), "setFormat12Hour", f24); cs(rv, clockId(s), "setFormat24Hour", f24) }
            HourFormat.H12 -> { cs(rv, clockId(s), "setFormat12Hour", f12); cs(rv, clockId(s), "setFormat24Hour", f12) }
        }
        cs(rv, R.id.date, "setFormat12Hour", s.dateFormat.pattern)
        cs(rv, R.id.date, "setFormat24Hour", s.dateFormat.pattern)

        vis(rv, R.id.date, s.showDate)
        vis(rv, R.id.ic_cal, s.showDate && kind != WidgetKind.SMALL)
        if (s.showDate && kind != WidgetKind.SMALL) IconKit.applySmall(ctx, rv, R.id.ic_cal, s.dateIcon, R.drawable.ic_calendar, primary, 16)
        vis(rv, R.id.location, s.showCity)
        vis(rv, R.id.ic_pin, s.showCity)
        if (s.showCity) IconKit.applySmall(ctx, rv, R.id.ic_pin, s.pinIcon, R.drawable.ic_pin, primary, 15)
        rv.setTextViewText(R.id.location, Repository.locationName(ctx, s))
        vis(rv, R.id.settings_btn, s.showSettingsShortcut)

        // ---------- Alarme programmee ----------
        val alarm = if (s.showAlarm) Repository.nextAlarm(ctx) else null
        vis(rv, R.id.alarm_box, alarm != null)
        if (alarm != null) {
            val aSize = s.dateSize * f[1] * 0.95f
            rv.setImageViewBitmap(R.id.alarm_icon, IconKit.tintedBitmap(ctx, R.drawable.ic_alarm, (aSize * 1.05f).toInt().coerceAtLeast(10), primary))
            vis(rv, R.id.alarm_text, kind != WidgetKind.MEDIUM)
            rv.setTextViewText(R.id.alarm_text, alarm)
            rv.setTextColor(R.id.alarm_text, primary)
            sp(rv, R.id.alarm_text, aSize)
        }

        // ---------- Meteo ----------
        val forced = preview != PreviewCondition.CURRENT
        val isDay = when {
            forced -> preview != PreviewCondition.CLEAR_NIGHT
            weather != null -> weather.isDayNow()
            else -> java.time.LocalTime.now().hour in 8..18
        }
        val code = when {
            forced -> WeatherCodes.codeFor(preview)
            weather != null -> weather.currentCode()
            else -> -1
        }
        val iconDp = when (kind) {
            WidgetKind.SMALL -> 38
            WidgetKind.MEDIUM -> 36
            WidgetKind.LARGE -> 48
        }
        IconKit.applyWeather(ctx, rv, R.id.w_icon, if (code >= 0) code else 2, isDay, s, primary, iconDp, emojis)

        var infoParts: List<String> = emptyList()
        if (weather != null) {
            rv.setTextViewText(R.id.temp, Units.temp(weather.temp, s.tempUnit))
            val t = weather.today()
            rv.setTextViewText(
                R.id.minmax,
                if (t != null) "${Units.temp(t.min, s.tempUnit)} / ${Units.temp(t.max, s.tempUnit)}" else ""
            )
            rv.setTextViewText(R.id.condition, WeatherCodes.label(if (code >= 0) code else weather.code, isDay))
            infoParts = fr.purestudio.horizon.data.Insights.infoItems(ctx, weather, s)
            rv.setTextViewText(R.id.details, infoParts.joinToString(" · "))
        } else {
            rv.setTextViewText(R.id.temp, if (forced) "12°" else "--°")
            rv.setTextViewText(R.id.minmax, if (forced) "8° / 15°" else "")
            rv.setTextViewText(R.id.condition, if (forced) WeatherCodes.label(code, isDay) else "Appuyez pour actualiser")
            rv.setTextViewText(R.id.details, if (forced) "Ressenti 10° · Vent 12 km/h · Hum. 70 %" else "")
        }
        vis(rv, R.id.minmax, s.showMinMax)
        vis(rv, R.id.condition, s.showCondition && !(kind == WidgetKind.MEDIUM && forecastOn))
        // Ligne d'infos : fixe, ou un element a la fois en fondu
        val detailsOn = s.showDetails && kind == WidgetKind.LARGE
        val rotate = detailsOn && s.animate && infoParts.size > 1
        vis(rv, R.id.details, detailsOn && !rotate)
        vis(rv, R.id.details_flip, rotate)
        if (rotate) listOf(R.id.d0, R.id.d1, R.id.d2, R.id.d3).forEachIndexed { i, id ->
            val pair = if (infoParts.size >= 4) "${infoParts[(2 * i) % infoParts.size]} · ${infoParts[(2 * i + 1) % infoParts.size]}"
            else infoParts[i % infoParts.size]
            rv.setTextViewText(id, pair)
            rv.setTextColor(id, primary)
        }

        // ---------- Podometre ----------
        val steps = Repository.stepsToday(ctx)
        vis(rv, R.id.steps_box, s.showSteps && (steps != null || !interactive))
        val nf = NumberFormat.getIntegerInstance(Locale.FRANCE)
        val stepsValue = steps ?: 0
        rv.setTextViewText(R.id.steps, if (kind == WidgetKind.MEDIUM) nf.format(stepsValue) else "${nf.format(stepsValue)} pas")

        // ---------- Previsions ----------
        vis(rv, R.id.forecast, forecastOn)
        vis(rv, R.id.extra_row, false)
        if (forecastOn) fillForecast(ctx, rv, s, weather, primary, lightPills, preview, if (kind == WidgetKind.MEDIUM) 0.82f else 1f, emojis)

        // ---------- Actions ----------
        if (interactive) bindActions(ctx, rv, s, widgetId)
        return rv
    }

    /** Vrai si une 2e ligne "risque de pluie" est utile sous les temperatures horaires. */
    private fun rainLineNeeded(s: Settings, weather: Weather?): Boolean =
        s.showPrecip && s.forecastMode == ForecastMode.HOURLY && weather != null &&
                weather.nextHours(s.forecastCount.coerceIn(2, 7)).any { it.precipProb >= 20 }

    private data class Slot(
        val label: String,
        val code: Int,
        val isDay: Boolean,
        val temp: CharSequence,
        val active: Boolean,
        val past: Boolean = false
    )

    private fun fillForecast(
        ctx: Context,
        rv: RemoteViews,
        s: Settings,
        weather: Weather?,
        color: Int,
        light: Boolean,
        preview: PreviewCondition,
        scale: Float,
        emojis: Map<String, String>
    ) {
        val large = scale >= 1f
        val labelSize = ((s.forecastSize - 2f) * scale).coerceAtLeast(9f)
        val tempSize = (s.forecastSize + 1f) * scale
        val iconDp = if (large) 28 else 18
        val forcedCode = if (preview != PreviewCondition.CURRENT) WeatherCodes.codeFor(preview) else -1
        val today = weather?.now()?.toLocalDate() ?: java.time.LocalDate.now()

        val rainLine = large && rainLineNeeded(s, weather)
        val fiveDays = s.forecastMode == ForecastMode.DAYS5
        val slots: List<Slot> = if (s.forecastMode == ForecastMode.DAILY || fiveDays) {
            // 5 jours a partir d'aujourd'hui, ou semaine fixe lundi -> dimanche ; aujourd'hui mis en avant
            val week = if (fiveDays) (0L until 5L).map { i ->
                val d = today.plusDays(i)
                d to weather?.days?.firstOrNull { it.date == d }
            } else weather?.weekDays() ?: run {
                val monday = today.with(java.time.DayOfWeek.MONDAY)
                (0L until 7L).map { monday.plusDays(it) to null }
            }
            week.map { (date, d) ->
                val name = if (fiveDays && date == today) "Auj." else date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.FRANCE)
                    .replaceFirstChar { it.titlecase(Locale.FRANCE) }
                val temp: CharSequence = if (d == null) "--°" else {
                    val max = Units.temp(d.max, s.tempUnit)
                    val min = Units.temp(d.min, s.tempUnit)
                    val sep = if (large) "\n" else " "
                    SpannableString("$max$sep$min").apply {
                        setSpan(RelativeSizeSpan(0.78f), max.length + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        setSpan(ForegroundColorSpan(withAlpha(color, 160)), max.length + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
                Slot(
                    label = name,
                    code = if (forcedCode >= 0) forcedCode else d?.code ?: 3,
                    isDay = true,
                    temp = temp,
                    active = date == today,
                    past = date.isBefore(today)
                )
            }
        } else {
            val count = s.forecastCount.coerceIn(2, 7)
            if (weather == null) List(count) { i ->
                val h = (java.time.LocalTime.now().hour + i + 1) % 24
                Slot(String.format(Locale.FRANCE, "%02dh", h), if (forcedCode >= 0) forcedCode else 0, h in 8..18, "--°", i == 0)
            } else weather.nextHours(count).mapIndexed { i, h ->
                val t = Units.temp(h.temp, s.tempUnit)
                val temp: CharSequence = if (rainLine) {
                    val pr = if (h.precipProb >= 20) "${h.precipProb}%" else " "
                    SpannableString("$t\n$pr").apply {
                        setSpan(RelativeSizeSpan(0.7f), t.length + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                        setSpan(ForegroundColorSpan(Color.parseColor(if (light) "#1D6FD8" else "#8CC8FF")), t.length + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                } else t
                Slot(
                    h.time.format(DateTimeFormatter.ofPattern("HH'h'")),
                    if (forcedCode >= 0) forcedCode else h.code,
                    h.isDay,
                    temp,
                    i == 0
                )
            }
        }

        rv.setInt(R.id.forecast, "setBackgroundResource", if (light) R.drawable.bar_light else R.drawable.bar_dark)
        CELLS.forEachIndexed { i, ids ->
            val slot = slots.getOrNull(i)
            if (slot == null) {
                rv.setViewVisibility(ids[0], View.GONE)
                return@forEachIndexed
            }
            rv.setViewVisibility(ids[0], View.VISIBLE)
            val bg = if (slot.active && s.highlightFirst) {
                if (light) R.drawable.cell_hl_light else R.drawable.cell_hl_dark
            } else 0
            rv.setInt(ids[0], "setBackgroundResource", bg)
            rv.setFloat(ids[0], "setAlpha", if (slot.past) 0.45f else 1f)
            rv.setTextViewText(ids[1], slot.label)
            IconKit.applyWeather(ctx, rv, ids[2], slot.code, slot.isDay, s, color, iconDp, emojis)
            rv.setTextViewText(ids[3], slot.temp)
            rv.setTextColor(ids[1], color)
            rv.setTextColor(ids[3], color)
            sp(rv, ids[1], labelSize)
            sp(rv, ids[3], tempSize)
        }
    }

    // ---------- Actions au clic ----------

    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun activityPi(ctx: Context, intent: Intent, code: Int): PendingIntent =
        PendingIntent.getActivity(ctx, code, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS)

    private fun broadcastPi(ctx: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(ctx, code, Intent(ctx, ActionReceiver::class.java).setAction(action), FLAGS)

    private fun bindActions(ctx: Context, rv: RemoteViews, s: Settings, widgetId: Int) {
        val base = widgetId * 10
        val settingsPi = activityPi(ctx, Intent(ctx, MainActivity::class.java), base + 1)

        val clockPi: PendingIntent? = when (s.clockTap) {
            ClockTap.AUTO -> activityPi(ctx, ClockApps.launchIntent(ctx), base + 2)
            ClockTap.APP -> activityPi(ctx, ClockApps.launchIntent(ctx, s.clockApp), base + 9)
            ClockTap.SETTINGS -> settingsPi
            ClockTap.NONE -> null
        }
        if (clockPi != null) {
            rv.setOnClickPendingIntent(clockId(s), clockPi)
            rv.setOnClickPendingIntent(R.id.date, clockPi)
        }

        val weatherPi = when (s.weatherTap) {
            WeatherTap.HORIZON -> activityPi(ctx, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, "detail"), base + 7)
            WeatherTap.APP_REFRESH -> activityPi(ctx, Intent(ctx, TapActivity::class.java), base + 3)
            WeatherTap.REFRESH -> broadcastPi(ctx, ActionReceiver.ACTION_REFRESH, base + 4)
            WeatherTap.TOGGLE -> broadcastPi(ctx, ActionReceiver.ACTION_TOGGLE, base + 5)
            WeatherTap.SETTINGS -> settingsPi
        }
        rv.setOnClickPendingIntent(R.id.weather_area, weatherPi)
        rv.setOnClickPendingIntent(R.id.forecast, weatherPi)

        val refreshPi = broadcastPi(ctx, ActionReceiver.ACTION_REFRESH, base + 6)
        rv.setOnClickPendingIntent(R.id.steps_box, refreshPi)
        rv.setOnClickPendingIntent(R.id.location, refreshPi)
        rv.setOnClickPendingIntent(R.id.settings_btn, settingsPi)
        rv.setOnClickPendingIntent(R.id.alarm_box, activityPi(ctx, ClockApps.launchIntent(ctx), base + 8))
    }

    // ---------- Utilitaires ----------

    private fun sp(rv: RemoteViews, id: Int, size: Float) = rv.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, size)
    private fun cs(rv: RemoteViews, id: Int, method: String, value: String) = rv.setCharSequence(id, method, value)
    private fun vis(rv: RemoteViews, id: Int, show: Boolean) = rv.setViewVisibility(id, if (show) View.VISIBLE else View.GONE)
    private fun withAlpha(c: Int, a: Int) = Color.argb(a, Color.red(c), Color.green(c), Color.blue(c))

    fun isDark(c: Int): Boolean {
        val l = 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)
        return l < 140
    }
}
