package fr.purestudio.horizon.data

import android.content.Context
import android.content.SharedPreferences

enum class BgMode(val label: String) {
    DYNAMIC("Ciel réel (suit la météo et l'heure)"),
    DARK("Fond sombre uni"),
    LIGHT("Fond clair uni"),
    AMOLED("Noir AMOLED"),
    GLASS("Verre dépoli"),
    NIGHT("Nuit étoilée (fixe)"),
    SUNSET("Coucher de soleil (fixe)"),
    ORANGE("Orange Pure"),
    MATERIAL_YOU("Material You (couleurs du téléphone)"),
    HOURS("Couleurs de l'heure (dégradé qui suit la journée)"),
    AURORA("Aurore boréale"),
    HALO("Halos de couleur")
}

enum class ClockFont(val label: String, val family: String) {
    MEDIUM("Standard", "sans-serif-medium"),
    LIGHT("Léger", "sans-serif-light"),
    THIN("Fin", "sans-serif-thin"),
    CONDENSED("Condensé", "sans-serif-condensed"),
    SERIF("Sérif", "serif"),
    BLACK("Gras", "sans-serif-black")
}

enum class Scenery(val label: String) {
    MOUNTAINS("Montagnes"),
    SEA("Bord de mer"),
    CITY("Ville"),
    NONE("Ciel seul")
}

enum class PreviewCondition(val label: String) {
    CURRENT("Météo actuelle"),
    CLEAR_DAY("Soleil"),
    CLEAR_NIGHT("Nuit claire"),
    CLOUDY("Nuages"),
    RAIN("Pluie"),
    SNOW("Neige"),
    STORM("Orage"),
    FOG("Brouillard"),
    TWILIGHT("Aube / crépuscule")
}

enum class HourFormat(val label: String) {
    AUTO("Automatique (format du système)"),
    H24("24 heures (22:12)"),
    H12("12 heures (10:12 PM)")
}

enum class DateFormat(val pattern: String) {
    SHORT("EEE d MMM"),
    LONG("EEEE d MMMM"),
    FULL("EEE d MMM yyyy"),
    DAY_MONTH("d MMMM"),
    NUMERIC_SHORT("EEE dd/MM"),
    NUMERIC("dd/MM/yyyy")
}

enum class ClockTap(val label: String) {
    AUTO("Automatique (application Horloge du téléphone)"),
    APP("Ouvrir une application choisie"),
    SETTINGS("Ouvrir les réglages du widget"),
    NONE("Ne rien faire")
}

enum class WeatherTap(val label: String) {
    HORIZON("Ouvrir la météo détaillée Horizon"),
    APP_REFRESH("Ouvrir une application Météo (+ actualiser)"),
    REFRESH("Actualiser les données uniquement"),
    TOGGLE("Basculer heure par heure / 5 jours"),
    SETTINGS("Ouvrir les réglages du widget")
}

enum class ForecastMode(val label: String) {
    HOURLY("Heure par heure"),
    DAYS5("5 jours (à partir d'aujourd'hui)"),
    DAILY("Semaine (lundi → dimanche)"),
    HIDDEN("Masqué (pas de prévisions)")
}

enum class WeatherSource(val label: String, val model: String?) {
    AUTO("Automatique — Open-Meteo (meilleur modèle local)", null),
    METEO_FRANCE("Météo-France (AROME / ARPEGE via Open-Meteo)", "meteofrance_seamless"),
    ECMWF("ECMWF (modèle européen via Open-Meteo)", "ecmwf_ifs025"),
    ICON("DWD ICON (modèle allemand via Open-Meteo)", "icon_seamless"),
    GFS("NOAA GFS (modèle américain via Open-Meteo)", "gfs_seamless")
}

enum class InfoItem(val label: String) {
    SMART("Résumé intelligent"),
    FEELS("Ressenti"),
    WIND("Vent"),
    HUMIDITY("Humidité"),
    RAIN("Risque de pluie"),
    UV("Indice UV"),
    AQI("Qualité de l'air"),
    SUN("Lever / coucher du soleil"),
    ALARM("Prochaine alarme");

    companion object {
        fun parse(raw: String): List<InfoItem> =
            raw.split(",").mapNotNull { n -> InfoItem.values().firstOrNull { it.name == n } }.distinct().sortedBy { it.ordinal }

        fun serialize(items: Collection<InfoItem>): String = items.sortedBy { it.ordinal }.joinToString(",") { it.name }
    }
}

enum class IconStyle(val label: String) {
    COLOR("Couleur (par défaut)"),
    MONO("Monochrome plein"),
    LINE("Trait fin"),
    EMOJI("Émojis (personnalisables)")
}

enum class TempUnit(val label: String) { C("Celsius (°C)"), F("Fahrenheit (°F)") }
enum class WindUnit(val label: String) { KMH("km/h"), MS("m/s"), MPH("mph") }
enum class LocationMode(val label: String) { GPS("Ma position (GPS)"), MANUAL("Ville choisie") }

data class Settings(
    // Fond
    val bgMode: BgMode = BgMode.DYNAMIC,
    val opacity: Int = 100,
    val cornerRadius: Int = 28,
    // Affichage
    val showDate: Boolean = true,
    val showCity: Boolean = true,
    val showMinMax: Boolean = true,
    val showCondition: Boolean = true,
    val showDetails: Boolean = true,
    val showSettingsShortcut: Boolean = false,
    // Podometre
    val showSteps: Boolean = true,
    val stepsIcon: String = "👣",
    // Icones
    val iconStyle: IconStyle = IconStyle.COLOR,
    val customEmojis: String = "",
    val dateIcon: String = "",
    val pinIcon: String = "",
    // Mises a jour
    val autoUpdate: Boolean = true,
    // Nouveautes 1.1
    val infoItems: String = "SMART,FEELS,WIND",
    val realMoon: Boolean = true,
    val showPrecip: Boolean = true,
    val rainAlert: Boolean = false,
    val animate: Boolean = true,
    val showAlarm: Boolean = true,
    val scenery: Scenery = Scenery.MOUNTAINS,
    val clockFont: ClockFont = ClockFont.MEDIUM,
    val stepsLive: Boolean = true,
    val stepsFilter: Boolean = true,
    val stepsColor: Int = 0,
    // Previsions
    val forecastMode: ForecastMode = ForecastMode.HOURLY,
    val forecastCount: Int = 7,
    val highlightFirst: Boolean = true,
    // Couleur du texte
    val autoTextColor: Boolean = true,
    val textColor: Int = 0xFFFFFFFF.toInt(),
    // Tailles (reference : widget complet 4x3)
    val dateSize: Float = 15f,
    val clockSize: Float = 60f,
    val citySize: Float = 15f,
    val tempSize: Float = 44f,
    val forecastSize: Float = 15f,
    val stepsSize: Float = 14f,
    // Formats
    val hourFormat: HourFormat = HourFormat.AUTO,
    val showSeconds: Boolean = false,
    val dateFormat: DateFormat = DateFormat.FULL,
    // Meteo
    val source: WeatherSource = WeatherSource.AUTO,
    val tempUnit: TempUnit = TempUnit.C,
    val windUnit: WindUnit = WindUnit.KMH,
    val refreshMinutes: Int = 30,
    // Localisation
    val locationMode: LocationMode = LocationMode.GPS,
    val manualName: String = "",
    val manualLat: Double = Double.NaN,
    val manualLon: Double = Double.NaN,
    // Actions
    val clockTap: ClockTap = ClockTap.AUTO,
    val clockApp: String = "",
    val weatherTap: WeatherTap = WeatherTap.APP_REFRESH,
    val weatherApp: String = ""
)

object SettingsStore {
    private const val FILE = "horizon_settings"

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private inline fun <reified T : Enum<T>> SharedPreferences.enumOf(key: String, def: T): T {
        val name = getString(key, null) ?: return def
        return enumValues<T>().firstOrNull { it.name == name } ?: def
    }

    private fun SharedPreferences.double(key: String): Double =
        getString(key, null)?.toDoubleOrNull() ?: Double.NaN

    fun load(ctx: Context): Settings {
        val p = prefs(ctx)
        val d = Settings()
        return Settings(
            bgMode = p.enumOf("bgMode", d.bgMode),
            opacity = p.getInt("opacity", d.opacity),
            cornerRadius = p.getInt("cornerRadius", d.cornerRadius),
            showDate = p.getBoolean("showDate", d.showDate),
            showCity = p.getBoolean("showCity", d.showCity),
            showMinMax = p.getBoolean("showMinMax", d.showMinMax),
            showCondition = p.getBoolean("showCondition", d.showCondition),
            showDetails = p.getBoolean("showDetails", d.showDetails),
            showSettingsShortcut = p.getBoolean("showSettingsShortcut", d.showSettingsShortcut),
            showSteps = p.getBoolean("showSteps", d.showSteps),
            stepsIcon = p.getString("stepsIcon", d.stepsIcon) ?: d.stepsIcon,
            iconStyle = p.enumOf("iconStyle", d.iconStyle),
            customEmojis = p.getString("customEmojis", "") ?: "",
            dateIcon = p.getString("dateIcon", "") ?: "",
            pinIcon = p.getString("pinIcon", "") ?: "",
            autoUpdate = p.getBoolean("autoUpdate", d.autoUpdate),
            infoItems = p.getString("infoItems", d.infoItems) ?: d.infoItems,
            realMoon = p.getBoolean("realMoon", d.realMoon),
            showPrecip = p.getBoolean("showPrecip", d.showPrecip),
            rainAlert = p.getBoolean("rainAlert", d.rainAlert),
            animate = p.getBoolean("animate", d.animate),
            showAlarm = p.getBoolean("showAlarm", d.showAlarm),
            scenery = p.enumOf("scenery", d.scenery),
            clockFont = p.enumOf("clockFont", d.clockFont),
            stepsLive = p.getBoolean("stepsRealtime", d.stepsLive),
            stepsFilter = p.getBoolean("stepsFilter", d.stepsFilter),
            stepsColor = p.getInt("stepsColor", d.stepsColor),
            forecastMode = p.enumOf("forecastMode", d.forecastMode),
            forecastCount = p.getInt("forecastCount", d.forecastCount),
            highlightFirst = p.getBoolean("highlightFirst", d.highlightFirst),
            autoTextColor = p.getBoolean("autoTextColor", d.autoTextColor),
            textColor = p.getInt("textColor", d.textColor),
            dateSize = p.getFloat("dateSize", d.dateSize),
            clockSize = p.getFloat("clockSize", d.clockSize),
            citySize = p.getFloat("citySize", d.citySize),
            tempSize = p.getFloat("tempSize", d.tempSize),
            forecastSize = p.getFloat("forecastSize", d.forecastSize),
            stepsSize = d.stepsSize, // taille fixe : le reglage a ete retire
            hourFormat = p.enumOf("hourFormat", d.hourFormat),
            showSeconds = p.getBoolean("showSeconds", d.showSeconds),
            dateFormat = p.enumOf("dateFormat", d.dateFormat),
            source = p.enumOf("source", d.source),
            tempUnit = p.enumOf("tempUnit", d.tempUnit),
            windUnit = p.enumOf("windUnit", d.windUnit),
            refreshMinutes = p.getInt("refreshMinutes", d.refreshMinutes),
            locationMode = p.enumOf("locationMode", d.locationMode),
            manualName = p.getString("manualName", d.manualName) ?: "",
            manualLat = p.double("manualLat"),
            manualLon = p.double("manualLon"),
            clockTap = p.enumOf("clockTap", d.clockTap),
            clockApp = p.getString("clockApp", "") ?: "",
            weatherTap = p.enumOf("weatherTap", d.weatherTap),
            weatherApp = p.getString("weatherApp", "") ?: ""
        )
    }

    fun save(ctx: Context, s: Settings) {
        prefs(ctx).edit()
            .putString("bgMode", s.bgMode.name)
            .putInt("opacity", s.opacity)
            .putInt("cornerRadius", s.cornerRadius)
            .putBoolean("showDate", s.showDate)
            .putBoolean("showCity", s.showCity)
            .putBoolean("showMinMax", s.showMinMax)
            .putBoolean("showCondition", s.showCondition)
            .putBoolean("showDetails", s.showDetails)
            .putBoolean("showSettingsShortcut", s.showSettingsShortcut)
            .putBoolean("showSteps", s.showSteps)
            .putString("stepsIcon", s.stepsIcon)
            .putString("iconStyle", s.iconStyle.name)
            .putString("customEmojis", s.customEmojis)
            .putString("dateIcon", s.dateIcon)
            .putString("pinIcon", s.pinIcon)
            .putBoolean("autoUpdate", s.autoUpdate)
            .putString("infoItems", s.infoItems)
            .putBoolean("realMoon", s.realMoon)
            .putBoolean("showPrecip", s.showPrecip)
            .putBoolean("rainAlert", s.rainAlert)
            .putBoolean("animate", s.animate)
            .putBoolean("showAlarm", s.showAlarm)
            .putString("scenery", s.scenery.name)
            .putString("clockFont", s.clockFont.name)
            .putBoolean("stepsRealtime", s.stepsLive)
            .putBoolean("stepsFilter", s.stepsFilter)
            .putInt("stepsColor", s.stepsColor)
            .putString("forecastMode", s.forecastMode.name)
            .putInt("forecastCount", s.forecastCount)
            .putBoolean("highlightFirst", s.highlightFirst)
            .putBoolean("autoTextColor", s.autoTextColor)
            .putInt("textColor", s.textColor)
            .putFloat("dateSize", s.dateSize)
            .putFloat("clockSize", s.clockSize)
            .putFloat("citySize", s.citySize)
            .putFloat("tempSize", s.tempSize)
            .putFloat("forecastSize", s.forecastSize)
            .putFloat("stepsSize", s.stepsSize)
            .putString("hourFormat", s.hourFormat.name)
            .putBoolean("showSeconds", s.showSeconds)
            .putString("dateFormat", s.dateFormat.name)
            .putString("source", s.source.name)
            .putString("tempUnit", s.tempUnit.name)
            .putString("windUnit", s.windUnit.name)
            .putInt("refreshMinutes", s.refreshMinutes)
            .putString("locationMode", s.locationMode.name)
            .putString("manualName", s.manualName)
            .putString("manualLat", s.manualLat.toString())
            .putString("manualLon", s.manualLon.toString())
            .putString("clockTap", s.clockTap.name)
            .putString("clockApp", s.clockApp)
            .putString("weatherTap", s.weatherTap.name)
            .putString("weatherApp", s.weatherApp)
            .apply()
    }

    /** Bascule rapide heures/jours depuis le widget. */
    fun toggleForecastMode(ctx: Context) {
        val s = load(ctx)
        val next = if (s.forecastMode == ForecastMode.HOURLY) ForecastMode.DAYS5 else ForecastMode.HOURLY
        save(ctx, s.copy(forecastMode = next))
    }
}
