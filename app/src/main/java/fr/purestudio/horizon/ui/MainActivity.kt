@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package fr.purestudio.horizon.ui

import android.Manifest
import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings as SysSettings
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.ui.text.style.TextOverflow
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import fr.purestudio.horizon.BuildConfig
import fr.purestudio.horizon.data.BgMode
import fr.purestudio.horizon.data.CityResult
import fr.purestudio.horizon.data.ClockTap
import fr.purestudio.horizon.data.DateFormat
import fr.purestudio.horizon.data.ForecastMode
import fr.purestudio.horizon.data.HourFormat
import fr.purestudio.horizon.data.IconStyle
import fr.purestudio.horizon.data.Updater
import fr.purestudio.horizon.widget.IconKit
import fr.purestudio.horizon.data.LocationMode
import fr.purestudio.horizon.data.PreviewCondition
import fr.purestudio.horizon.data.Repository
import fr.purestudio.horizon.data.Settings
import fr.purestudio.horizon.data.SettingsStore
import fr.purestudio.horizon.data.TempUnit
import fr.purestudio.horizon.data.UpdateInfo
import fr.purestudio.horizon.data.Weather
import fr.purestudio.horizon.data.WeatherSource
import fr.purestudio.horizon.data.WeatherTap
import fr.purestudio.horizon.data.WindUnit
import fr.purestudio.horizon.widget.BackgroundRenderer
import fr.purestudio.horizon.widget.WeatherApps
import fr.purestudio.horizon.widget.WidgetKind
import fr.purestudio.horizon.widget.WidgetRenderer
import fr.purestudio.horizon.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val widgetId = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val configMode = widgetId != AppWidgetManager.INVALID_APPWIDGET_ID
        var initialKind = WidgetKind.LARGE
        if (configMode) {
            // Le widget est ajoute meme si l'utilisateur quitte sans valider
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(widgetId)
            initialKind = WidgetUpdater.kindOf(info?.provider?.className) ?: WidgetKind.LARGE
        }

        handleInstallIntent(intent)

        setContent {
            HorizonTheme {
                SettingsScreen(
                    initialKind = initialKind,
                    resumeTick = resumeTick,
                    onApplied = { if (configMode) finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleInstallIntent(intent)
    }

    private fun handleInstallIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(Updater.EXTRA_INSTALL, false) == true) {
            Updater.readyApk(this)?.let { Updater.install(this, it) }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++
    }
}

private data class AppEntry(val label: String, val pkg: String)

private fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

private fun appLabel(ctx: Context, pkg: String): String = try {
    ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
} catch (e: Exception) {
    pkg
}

@SuppressLint("QueryPermissionsNeeded")
@Suppress("DEPRECATION")
private fun launcherApps(ctx: Context): List<AppEntry> {
    val pm = ctx.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(intent, 0)
        .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
        .distinctBy { it.pkg }
        .filter { it.pkg != ctx.packageName }
        .sortedBy { it.label.lowercase(Locale.FRANCE) }
}

private val STEP_ICONS = listOf("👟", "🚶", "🏃", "🥾", "🔥", "⚡", "👣")
private val TEXT_COLORS = listOf(
    0xFFFFFFFF, 0xFF9E9E9E, 0xFFFFD978, 0xFF8FD6F8, 0xFF9BE7B5, 0xFFFDAEBB, 0xFFE46A2E, 0xFF1B1F27
).map { it.toInt() }

private enum class Page(val emoji: String, val title: String) {
    APPEARANCE("🎨", "Apparence"),
    CONTENT("🧩", "Éléments affichés"),
    WEATHER("🌤️", "Météo & prévisions"),
    CLOCK("🕒", "Heure & date"),
    ICONS("✨", "Icônes"),
    STEPS("👣", "Podomètre"),
    LOCATION("📍", "Localisation"),
    ACTIONS("👆", "Actions au clic"),
    SYSTEM("⚙️", "Système & mises à jour")
}

private fun hhmm(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))

@Composable
fun SettingsScreen(initialKind: WidgetKind, resumeTick: MutableIntState, onApplied: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var saved by remember { mutableStateOf(SettingsStore.load(ctx)) }
    var draft by remember { mutableStateOf(saved) }
    var weather by remember { mutableStateOf(Repository.cachedWeather(ctx)) }
    var kind by remember { mutableStateOf(initialKind) }
    var previewCond by remember { mutableStateOf(PreviewCondition.CURRENT) }
    var tick by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<String?>(null) }
    var update by remember { mutableStateOf<UpdateInfo?>(null) }
    var page by remember { mutableStateOf<Page?>(null) }
    var showPreview by remember { mutableStateOf(true) }
    var confirmReset by remember { mutableStateOf(false) }
    val resumed = resumeTick.intValue

    fun doRefresh() {
        if (refreshing) return
        scope.launch {
            refreshing = true
            try {
                Repository.updateSteps(ctx)
            } catch (_: Exception) {
            }
            val err = Repository.refresh(ctx)
            weather = Repository.cachedWeather(ctx)
            WidgetUpdater.updateAll(ctx)
            refreshing = false
            tick++
            toast(ctx, err ?: "Météo actualisée ✓")
        }
    }

    fun applyNow() {
        val old = saved
        SettingsStore.save(ctx, draft)
        saved = draft
        WidgetUpdater.updateAll(ctx)
        if (old.refreshMinutes != draft.refreshMinutes) WidgetUpdater.schedule(ctx, replace = true)
        if (old.autoUpdate != draft.autoUpdate) Updater.schedule(ctx, draft.autoUpdate)
        val needRefresh = old.source != draft.source || old.locationMode != draft.locationMode ||
                old.manualLat != draft.manualLat || old.manualLon != draft.manualLon
        if (needRefresh) doRefresh() else toast(ctx, "Widget mis à jour ✓")
        onApplied()
    }

    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        tick++
        if (res.values.any { it }) doRefresh()
    }
    val bgLocLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val stepLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scope.launch {
            Repository.updateSteps(ctx)
            WidgetUpdater.updateAll(ctx)
            tick++
        }
    }

    LaunchedEffect(Unit) {
        WidgetUpdater.schedule(ctx, replace = false)
        WidgetUpdater.updateAll(ctx)
        Updater.schedule(ctx, saved.autoUpdate)
        Updater.cleanup(ctx)
        if (draft.locationMode == LocationMode.GPS && !Repository.hasLocationPermission(ctx)) {
            locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else if (weather == null || System.currentTimeMillis() - Repository.lastSync(ctx) > 20 * 60_000L) {
            doRefresh()
        }
    }

    BackHandler(enabled = page != null) { page = null }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Button(
                    onClick = { applyNow() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .height(58.dp),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Text(
                        if (draft != saved) "Appliquer au widget •" else "Appliquer au widget",
                        fontSize = 18.sp, fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding())
                .statusBarsPadding()
        ) {
            // ---------- Barre de titre ----------
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val current = page
                if (current != null) {
                    IconButton(onClick = { page = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                    Text("${current.emoji}  ${current.title}", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                } else {
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Horizon", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Hint("Heure, météo et pas — en un coup d'œil")
                    }
                }
                FilterChip(
                    selected = showPreview,
                    onClick = { showPreview = !showPreview },
                    label = { Text(if (showPreview) "Aperçu ▴" else "Aperçu ▾") }
                )
            }

            // ---------- Apercu (toujours visible) ----------
            if (showPreview) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        WidgetKind.entries.forEachIndexed { i, k ->
                            SegmentedButton(
                                selected = kind == k,
                                onClick = { kind = k },
                                shape = SegmentedButtonDefaults.itemShape(i, WidgetKind.entries.size)
                            ) { Text(k.label) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    WidgetPreview(kind, draft, weather, previewCond, tick + resumed)
                    if (previewCond != PreviewCondition.CURRENT) {
                        Hint("Aperçu simulé : ${previewCond.label} (le widget affiche la météo réelle)")
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }

            // ---------- Contenu ----------
            LazyColumn(Modifier.fillMaxSize()) {
                when (page) {
                    null -> {
                        item {
                            Column(Modifier.padding(horizontal = 16.dp)) {
                                ButtonRow {
                                    TonalButton("➕ Ajouter à l'accueil", Modifier.weight(1f)) {
                                        val mgr = AppWidgetManager.getInstance(ctx)
                                        val cls = WidgetUpdater.providers.getValue(kind)
                                        if (mgr.isRequestPinAppWidgetSupported) {
                                            mgr.requestPinAppWidget(ComponentName(ctx, cls), null, null)
                                        } else toast(ctx, "Ajoutez le widget depuis l'écran d'accueil (appui long → Widgets)")
                                    }
                                    TonalButton(if (refreshing) "Actualisation…" else "↻ Actualiser", Modifier.weight(1f), enabled = !refreshing) {
                                        doRefresh()
                                    }
                                }
                                StatusLine(draft, tick + resumed)
                            }
                        }
                        item { GroupTitle("Personnaliser") }
                        item {
                            MenuCard(
                                listOf(
                                    Page.APPEARANCE to "${draft.bgMode.label.substringBefore(" (")} · opacité ${draft.opacity} %",
                                    Page.CONTENT to contentSummary(draft),
                                    Page.ICONS to draft.iconStyle.label.substringBefore(" ("),
                                    Page.CLOCK to "${if (draft.hourFormat == HourFormat.AUTO) "Format système" else draft.hourFormat.label.substringBefore(" (")} · " +
                                            LocalDateTime.now().format(DateTimeFormatter.ofPattern(draft.dateFormat.pattern, Locale.FRANCE))
                                )
                            ) { page = it }
                        }
                        item { GroupTitle("Données") }
                        item {
                            MenuCard(
                                listOf(
                                    Page.WEATHER to "${draft.forecastMode.label.substringBefore(" (")} · ${draft.source.label.substringBefore(" (").substringBefore(" —")}",
                                    Page.LOCATION to if (draft.locationMode == LocationMode.MANUAL && draft.manualName.isNotBlank()) draft.manualName
                                    else "GPS · ${Repository.locationName(ctx, draft)}",
                                    Page.STEPS to if (draft.showSteps) "Affiché · ${draft.stepsIcon}" else "Masqué"
                                )
                            ) { page = it }
                        }
                        item { GroupTitle("Comportement") }
                        item {
                            MenuCard(
                                listOf(
                                    Page.ACTIONS to "Heure : ${draft.clockTap.label.substringBefore(" (").lowercase()} · Météo : ${draft.weatherTap.label.substringBefore(" (").lowercase()}",
                                    Page.SYSTEM to "v${BuildConfig.VERSION_NAME} · mises à jour ${if (draft.autoUpdate) "auto" else "manuelles"}"
                                )
                            ) { page = it }
                        }
                        item { Spacer(Modifier.height(12.dp)) }
                    }

                    // ================= APPARENCE =================
                    Page.APPEARANCE -> {
                        item {
                            SectionCard("Fond") {
                                BgMode.entries.forEach { m ->
                                    val colors = BackgroundRenderer.swatch(ctx, m).map { Color(it) }
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { draft = draft.copy(bgMode = m) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(selected = draft.bgMode == m, onClick = null, modifier = Modifier.padding(start = 4.dp, end = 10.dp))
                                        Box(
                                            Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(Brush.verticalGradient(colors))
                                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                        )
                                        Text(m.label, fontSize = 16.sp, modifier = Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp))
                                    }
                                }
                                if (draft.bgMode == BgMode.DYNAMIC) {
                                    Label("Tester une condition dans l'aperçu :")
                                    ChipRow(PreviewCondition.entries, previewCond, { it.label }) { previewCond = it }
                                }
                            }
                        }
                        item {
                            SectionCard("Transparence & forme") {
                                SliderRow("Opacité du fond", draft.opacity.toFloat(), 0f..100f, 5f, " %") { draft = draft.copy(opacity = it.toInt()) }
                                SliderRow("Arrondi des coins", draft.cornerRadius.toFloat(), 0f..40f, 2f, " dp") { draft = draft.copy(cornerRadius = it.toInt()) }
                            }
                        }
                        item {
                            var hex by remember { mutableStateOf(String.format("#%06X", 0xFFFFFF and draft.textColor)) }
                            SectionCard("Couleur du texte") {
                                SwitchRow("Automatique (selon le fond)", draft.autoTextColor) { draft = draft.copy(autoTextColor = it) }
                                Spacer(Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    TEXT_COLORS.forEach { c ->
                                        val sel = !draft.autoTextColor && draft.textColor == c
                                        Box(
                                            Modifier
                                                .size(44.dp)
                                                .clip(CircleShape)
                                                .background(Color(c))
                                                .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                                .clickable {
                                                    draft = draft.copy(autoTextColor = false, textColor = c)
                                                    hex = String.format("#%06X", 0xFFFFFF and c)
                                                }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                ButtonRow {
                                    OutlinedTextField(
                                        value = hex, onValueChange = { hex = it.take(9) }, singleLine = true,
                                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), label = { Text("Code hex") }
                                    )
                                    TonalButton("Appliquer", Modifier) {
                                        try {
                                            val c = android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex")
                                            draft = draft.copy(autoTextColor = false, textColor = c or (0xFF shl 24))
                                        } catch (e: Exception) {
                                            toast(ctx, "Couleur invalide (ex. : #FFFFFF)")
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            SectionCard("Tailles du texte", "Valeurs du 4×3 ; le 4×2 et le 4×1 s'adaptent automatiquement.") {
                                SliderRow("Heure", draft.clockSize, 30f..96f, 1f, " sp") { draft = draft.copy(clockSize = it) }
                                SliderRow("Date", draft.dateSize, 10f..26f, 1f, " sp") { draft = draft.copy(dateSize = it) }
                                SliderRow("Nom de la ville", draft.citySize, 10f..24f, 1f, " sp") { draft = draft.copy(citySize = it) }
                                SliderRow("Température", draft.tempSize, 20f..72f, 1f, " sp") { draft = draft.copy(tempSize = it) }
                                SliderRow("Prévisions", draft.forecastSize, 10f..22f, 1f, " sp") { draft = draft.copy(forecastSize = it) }
                                SliderRow("Podomètre", draft.stepsSize, 10f..22f, 1f, " sp") { draft = draft.copy(stepsSize = it) }
                                TonalButton("Tailles par défaut", Modifier) {
                                    val d = Settings()
                                    draft = draft.copy(
                                        clockSize = d.clockSize, dateSize = d.dateSize, citySize = d.citySize,
                                        tempSize = d.tempSize, forecastSize = d.forecastSize, stepsSize = d.stepsSize
                                    )
                                }
                            }
                        }
                    }

                    // ================= ELEMENTS AFFICHES =================
                    Page.CONTENT -> item {
                        SectionCard("Ce que montre le widget", "Activez ou masquez chaque élément.") {
                            SwitchRow("📅  Date", draft.showDate) { draft = draft.copy(showDate = it) }
                            SwitchRow("📍  Nom de la ville", draft.showCity) { draft = draft.copy(showCity = it) }
                            SwitchRow("🌡️  Min / max du jour", draft.showMinMax) { draft = draft.copy(showMinMax = it) }
                            SwitchRow("☁️  Condition (Ensoleillé…)", draft.showCondition, "Widget 4×3") { draft = draft.copy(showCondition = it) }
                            SwitchRow("💨  Ressenti · vent · humidité", draft.showDetails, "Widget 4×3") { draft = draft.copy(showDetails = it) }
                            SwitchRow("👣  Podomètre", draft.showSteps, "Widgets 4×2 et 4×3") { draft = draft.copy(showSteps = it) }
                            SwitchRow(
                                "📊  Prévisions",
                                draft.forecastMode != ForecastMode.HIDDEN,
                                "Widgets 4×2 et 4×3 · réglages dans Météo & prévisions"
                            ) { on ->
                                draft = draft.copy(forecastMode = if (on) ForecastMode.HOURLY else ForecastMode.HIDDEN)
                            }
                            SwitchRow("⋯  Raccourci discret vers les réglages", draft.showSettingsShortcut) { draft = draft.copy(showSettingsShortcut = it) }
                        }
                    }

                    // ================= METEO =================
                    Page.WEATHER -> {
                        item {
                            SectionCard("Prévisions", "Widgets 4×2 et 4×3.") {
                                RadioGroup(ForecastMode.entries, draft.forecastMode, { it.label }) { draft = draft.copy(forecastMode = it) }
                                if (draft.forecastMode == ForecastMode.HOURLY) {
                                    SliderRow("Nombre de créneaux d'1 h", draft.forecastCount.toFloat(), 2f..7f, 1f) { draft = draft.copy(forecastCount = it.toInt()) }
                                }
                                if (draft.forecastMode == ForecastMode.DAILY) {
                                    Hint("Semaine en cours, du lundi au dimanche. Les jours passés sont estompés.")
                                }
                                if (draft.forecastMode != ForecastMode.HIDDEN) {
                                    SwitchRow("Mettre en avant l'heure en cours / aujourd'hui", draft.highlightFirst) { draft = draft.copy(highlightFirst = it) }
                                }
                            }
                        }
                        item {
                            SectionCard("Unités") {
                                Label("Température")
                                ChipRow(TempUnit.entries, draft.tempUnit, { it.label }) { draft = draft.copy(tempUnit = it) }
                                Label("Vent")
                                ChipRow(WindUnit.entries, draft.windUnit, { it.label }) { draft = draft.copy(windUnit = it) }
                            }
                        }
                        item {
                            val last = remember(tick, resumed) { Repository.lastSync(ctx) }
                            val err = remember(tick, resumed) { Repository.lastError(ctx) }
                            val src = remember(tick, resumed) { Repository.lastSource(ctx) }
                            SectionCard(
                                "Source & actualisation",
                                if (last == 0L) "Dernière synchro : jamais" else "Dernière synchro : $src à ${hhmm(last)}"
                            ) {
                                if (err.isNotBlank()) Hint(err, MaterialTheme.colorScheme.error)
                                Label("Modèle météo (gratuit, sans clé API)")
                                RadioGroup(WeatherSource.entries, draft.source, { it.label }) { draft = draft.copy(source = it) }
                                Label("Actualisation automatique")
                                ChipRow(listOf(15, 30, 60, 120, 180), draft.refreshMinutes, { if (it < 60) "$it min" else "${it / 60} h" }) {
                                    draft = draft.copy(refreshMinutes = it)
                                }
                                TonalButton(if (refreshing) "Actualisation…" else "↻ Actualiser maintenant", enabled = !refreshing) { doRefresh() }
                            }
                        }
                    }

                    // ================= HEURE & DATE =================
                    Page.CLOCK -> {
                        item {
                            val now = remember(resumed) { LocalDateTime.now() }
                            val sys24 = android.text.format.DateFormat.is24HourFormat(ctx)
                            SectionCard("Heure") {
                                RadioGroup(HourFormat.entries, draft.hourFormat, {
                                    when (it) {
                                        HourFormat.AUTO -> "Automatique (${if (sys24) "24 h" else "12 h"}, comme le téléphone)"
                                        HourFormat.H24 -> "24 heures (${now.format(DateTimeFormatter.ofPattern("HH:mm"))})"
                                        HourFormat.H12 -> "12 heures (${now.format(DateTimeFormatter.ofPattern("h:mm a", Locale.US))})"
                                    }
                                }) { draft = draft.copy(hourFormat = it) }
                                SwitchRow("Afficher les secondes", draft.showSeconds, "Consomme un peu plus de batterie") { draft = draft.copy(showSeconds = it) }
                            }
                        }
                        item {
                            val today = remember(resumed) { LocalDateTime.now() }
                            SectionCard("Date") {
                                RadioGroup(DateFormat.entries, draft.dateFormat, {
                                    today.format(DateTimeFormatter.ofPattern(it.pattern, Locale.FRANCE))
                                }) { draft = draft.copy(dateFormat = it) }
                            }
                        }
                    }

                    // ================= ICONES =================
                    Page.ICONS -> item { IconsSection(draft) { draft = it } }

                    // ================= PODOMETRE =================
                    Page.STEPS -> item {
                        val hasSensor = Repository.hasStepSensor(ctx)
                        val hasPerm = remember(tick, resumed) { Repository.hasStepPermission(ctx) }
                        val steps = remember(tick, resumed) { Repository.stepsToday(ctx) }
                        var custom by remember { mutableStateOf(draft.stepsIcon) }
                        SectionCard("Podomètre", "Capteur du téléphone, sans compte Google.") {
                            SwitchRow("Afficher les pas du jour", draft.showSteps) { draft = draft.copy(showSteps = it) }
                            when {
                                !hasSensor -> Hint("Aucun capteur de pas détecté sur ce téléphone.", MaterialTheme.colorScheme.error)
                                !hasPerm -> {
                                    Hint("Autorisation « Activité physique » nécessaire.", MaterialTheme.colorScheme.error)
                                    TonalButton("Autoriser le podomètre") {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) stepLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                                    }
                                }
                                else -> Hint(
                                    "Actif · ${NumberFormat.getIntegerInstance(Locale.FRANCE).format(steps ?: 0)} pas aujourd'hui. Appuyez sur le compteur du widget pour l'actualiser.",
                                    Color(0xFF16A34A)
                                )
                            }
                            Label("Icône")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                STEP_ICONS.forEach { e ->
                                    val sel = draft.stepsIcon == e
                                    Box(
                                        Modifier
                                            .size(50.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background)
                                            .border(
                                                if (sel) 2.dp else 1.dp,
                                                if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                                RoundedCornerShape(16.dp)
                                            )
                                            .clickable { draft = draft.copy(stepsIcon = e); custom = e },
                                        contentAlignment = Alignment.Center
                                    ) { Text(e, fontSize = 24.sp) }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            ButtonRow {
                                OutlinedTextField(
                                    value = custom, onValueChange = { custom = it.take(4) },
                                    singleLine = true, modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(16.dp), label = { Text("Votre émoji") }
                                )
                                TonalButton("Appliquer", Modifier) { if (custom.isNotBlank()) draft = draft.copy(stepsIcon = custom.trim()) }
                            }
                            SliderRow("Taille", draft.stepsSize, 10f..22f, 1f, " sp") { draft = draft.copy(stepsSize = it) }
                            TonalButton("Remettre le compteur à 0", Modifier) {
                                Repository.resetSteps(ctx)
                                WidgetUpdater.updateAll(ctx)
                                tick++
                            }
                        }
                    }

                    // ================= LOCALISATION =================
                    Page.LOCATION -> item {
                        LocationSection(
                            draft = draft,
                            permTick = tick + resumed,
                            onChange = { draft = it },
                            onAskLocation = {
                                locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            },
                            onAskBackground = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) bgLocLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                            }
                        )
                    }

                    // ================= ACTIONS =================
                    Page.ACTIONS -> {
                        item {
                            SectionCard("Appui sur l'heure ou la date") {
                                RadioGroup(ClockTap.entries, draft.clockTap, { it.label }) { draft = draft.copy(clockTap = it) }
                                if (draft.clockTap == ClockTap.APP) {
                                    Hint("Application : " + if (draft.clockApp.isBlank()) "aucune (Horloge système)" else appLabel(ctx, draft.clockApp))
                                    TonalButton("Choisir l'application") { picker = "clock" }
                                }
                            }
                        }
                        item {
                            SectionCard("Appui sur la météo ou les prévisions") {
                                RadioGroup(WeatherTap.entries, draft.weatherTap, { it.label }) { draft = draft.copy(weatherTap = it) }
                                if (draft.weatherTap == WeatherTap.APP_REFRESH) {
                                    val auto = remember { WeatherApps.detect(ctx) }
                                    Hint(
                                        "Application : " + if (draft.weatherApp.isNotBlank()) appLabel(ctx, draft.weatherApp)
                                        else "détection auto (" + (auto?.let { appLabel(ctx, it) } ?: "Horizon") + ")"
                                    )
                                    TonalButton("Choisir l'application") { picker = "weather" }
                                }
                            }
                        }
                        item {
                            SectionCard("Autres zones") {
                                Hint("Appui sur la ville ou le podomètre : actualisation rapide.")
                                SwitchRow("Raccourci « ⋯ » vers les réglages", draft.showSettingsShortcut) { draft = draft.copy(showSettingsShortcut = it) }
                            }
                        }
                    }

                    // ================= SYSTEME =================
                    Page.SYSTEM -> {
                        item {
                            var checking by remember { mutableStateOf(false) }
                            val ready = remember(resumed, tick) { Updater.readyApk(ctx) }
                            SectionCard("Mises à jour", "Version installée : v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})") {
                                SwitchRow(
                                    "Mises à jour automatiques",
                                    draft.autoUpdate,
                                    "Téléchargées en Wi-Fi, puis une notification propose l'installation"
                                ) {
                                    draft = draft.copy(autoUpdate = it)
                                    if (it && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                if (ready != null) {
                                    Hint("Une mise à jour est déjà téléchargée.", Color(0xFF16A34A))
                                    TonalButton("Installer la mise à jour") { Updater.install(ctx, ready) }
                                }
                                TonalButton(if (checking) "Vérification…" else "Vérifier maintenant", enabled = !checking) {
                                    checking = true
                                    scope.launch {
                                        val info = Updater.check()
                                        checking = false
                                        when {
                                            info == null -> toast(ctx, "Impossible de joindre GitHub")
                                            info.versionCode > BuildConfig.VERSION_CODE -> update = info
                                            else -> toast(ctx, "Vous avez la dernière version ✓")
                                        }
                                    }
                                }
                            }
                        }
                        item {
                            val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
                            val unrestricted = remember(resumed) { pm.isIgnoringBatteryOptimizations(ctx.packageName) }
                            SectionCard("Batterie & arrière-plan") {
                                Hint(
                                    if (unrestricted) "Batterie : non restreinte ✓" else "Batterie optimisée : le widget peut s'actualiser moins souvent.",
                                    if (unrestricted) Color(0xFF16A34A) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!unrestricted) {
                                    TonalButton("Autoriser l'activité en arrière-plan") {
                                        try {
                                            @SuppressLint("BatteryLife")
                                            val i = Intent(SysSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
                                            ctx.startActivity(i)
                                        } catch (e: Exception) {
                                            ctx.startActivity(Intent(SysSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                        }
                                    }
                                }
                                TonalButton("Infos de l'appli (autorisations, lancement auto)") {
                                    ctx.startActivity(Intent(SysSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                                }
                            }
                        }
                        item {
                            SectionCard("Réinitialiser") {
                                Hint("Remet tous les réglages par défaut (la ville choisie est conservée).")
                                TonalButton("Réglages par défaut", Modifier) { confirmReset = true }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }

    // ---------- Dialogues ----------
    picker?.let { target ->
        AppPickerDialog(
            title = if (target == "clock") "Application Horloge" else "Application Météo",
            onDismiss = { picker = null },
            onPick = { pkg ->
                draft = if (target == "clock") draft.copy(clockApp = pkg) else draft.copy(weatherApp = pkg)
                picker = null
            }
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Réglages par défaut ?") },
            text = { Text("Tous les réglages reviendront à leur valeur d'origine. Pensez à appuyer sur « Appliquer au widget ».") },
            confirmButton = {
                TextButton(onClick = {
                    draft = Settings(
                        locationMode = draft.locationMode, manualName = draft.manualName,
                        manualLat = draft.manualLat, manualLon = draft.manualLon
                    )
                    confirmReset = false
                }) { Text("Réinitialiser") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Annuler") } }
        )
    }

    update?.let { info ->
        var progress by remember { mutableStateOf<Float?>(null) }
        AlertDialog(
            onDismissRequest = { if (progress == null) update = null },
            title = { Text("Mise à jour disponible") },
            text = {
                Column {
                    Text("La version ${info.versionName} est disponible (vous avez la ${BuildConfig.VERSION_NAME}).")
                    progress?.let {
                        Spacer(Modifier.height(14.dp))
                        LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        Hint("Téléchargement… ${(it * 100).toInt()} %")
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = progress == null, onClick = {
                    progress = 0f
                    scope.launch {
                        val apk = Updater.download(ctx, info) { p -> scope.launch { progress = p } }
                        progress = null
                        update = null
                        if (apk != null) Updater.install(ctx, apk)
                        else ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.pageUrl)))
                    }
                }) { Text("Télécharger et installer") }
            },
            dismissButton = { TextButton(enabled = progress == null, onClick = { update = null }) { Text("Plus tard") } }
        )
    }
}

private fun contentSummary(s: Settings): String {
    val on = listOfNotNull(
        "date".takeIf { s.showDate },
        "ville".takeIf { s.showCity },
        "min/max".takeIf { s.showMinMax },
        "pas".takeIf { s.showSteps },
        "prévisions".takeIf { s.forecastMode != ForecastMode.HIDDEN },
        "détails".takeIf { s.showDetails }
    )
    return if (on.isEmpty()) "Heure et température seules" else on.joinToString(" · ").replaceFirstChar { it.uppercase() }
}

@Composable
private fun GroupTitle(text: String) {
    Text(
        text.uppercase(Locale.FRANCE),
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 28.dp, top = 18.dp, bottom = 2.dp)
    )
}

@Composable
private fun MenuCard(entries: List<Pair<Page, String>>, onOpen: (Page) -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        entries.forEachIndexed { i, (p, summary) ->
            if (i > 0) HorizontalDivider(Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(p) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) { Text(p.emoji, fontSize = 20.sp) }
                Column(
                    Modifier
                        .weight(1f)
                        .padding(start = 14.dp)
                ) {
                    Text(p.title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
                    Text(
                        summary, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Text("›", fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StatusLine(s: Settings, tick: Int) {
    val ctx = LocalContext.current
    val last = remember(tick) { Repository.lastSync(ctx) }
    val err = remember(tick) { Repository.lastError(ctx) }
    val locOk = remember(tick) { s.locationMode == LocationMode.MANUAL || Repository.hasLocationPermission(ctx) }
    val text = when {
        !locOk -> "⚠️ Localisation non autorisée — ouvrez « Localisation »"
        err.isNotBlank() -> "⚠️ $err"
        last == 0L -> "Pas encore de données météo"
        else -> "✓ ${Repository.locationName(ctx, s)} · météo à jour à ${hhmm(last)}"
    }
    Hint(
        text,
        if (text.startsWith("⚠️")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) })
        }
    }
}

@Composable
private fun WidgetPreview(kind: WidgetKind, s: Settings, weather: Weather?, cond: PreviewCondition, tick: Int) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF9DB4D6), Color(0xFF51668C), Color(0xFF2A3550))))
            .padding(10.dp)
    ) {
        val wDp = maxWidth.value.toInt()
        val hDp = when (kind) {
            WidgetKind.SMALL -> 84
            WidgetKind.MEDIUM -> 176
            WidgetKind.LARGE -> 268
        }
        key(kind, s, weather, cond, tick) {
            AndroidView(
                factory = { c ->
                    FrameLayout(c).apply {
                        try {
                            val rv = WidgetRenderer.build(c, kind, s, weather, wDp, hDp, preview = cond, interactive = false)
                            addView(rv.apply(c, this), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                        } catch (e: Exception) {
                            android.util.Log.e("Horizon", "Apercu impossible", e)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(hDp.dp)
            )
        }
    }
}

@Composable
private fun LocationSection(
    draft: Settings,
    permTick: Int,
    onChange: (Settings) -> Unit,
    onAskLocation: () -> Unit,
    onAskBackground: () -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<CityResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    val hasLoc = remember(permTick) { Repository.hasLocationPermission(ctx) }
    val hasFine = remember(permTick) { Repository.hasFineLocation(ctx) }
    val hasBg = remember(permTick) { Repository.hasBackgroundLocation(ctx) }
    val ok = Color(0xFF16A34A)

    SectionCard("Localisation") {
        RadioGroup(LocationMode.entries, draft.locationMode, { it.label }) { onChange(draft.copy(locationMode = it)) }
        if (draft.locationMode == LocationMode.GPS) {
            when {
                !hasLoc -> {
                    Hint("Localisation non autorisée", MaterialTheme.colorScheme.error)
                    TonalButton("Autoriser la localisation") { onAskLocation() }
                }
                !hasBg -> {
                    Hint("Localisation ${if (hasFine) "précise" else "approximative"} : OK · arrière-plan : non autorisé", MaterialTheme.colorScheme.onSurfaceVariant)
                    Hint("Sans l'arrière-plan, la position est mise à jour à l'ouverture de l'appli.")
                    TonalButton("Autoriser « Toujours » (recommandé)") { onAskBackground() }
                }
                else -> Hint("Localisation ${if (hasFine) "précise" else "approximative"} + arrière-plan : OK", ok)
            }
            Hint("Position actuelle : " + Repository.locationName(ctx, draft))
        } else {
            if (draft.manualName.isNotBlank()) Hint("Ville choisie : ${draft.manualName}", ok)
            Spacer(Modifier.height(6.dp))
            ButtonRow {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp),
                    placeholder = { Text("Ex. : Cagnes-sur-Mer") }
                )
                TonalButton("Chercher", Modifier, enabled = !searching) {
                    searching = true
                    scope.launch {
                        results = Repository.searchCity(query)
                        searching = false
                        if (results.isEmpty()) toast(ctx, "Aucune ville trouvée")
                    }
                }
            }
            if (searching) CircularProgressIndicator(Modifier.padding(8.dp).size(24.dp))
            results.forEach { r ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onChange(draft.copy(locationMode = LocationMode.MANUAL, manualName = r.name, manualLat = r.lat, manualLon = r.lon))
                            results = emptyList()
                            query = ""
                        }
                        .padding(vertical = 10.dp, horizontal = 4.dp)
                ) {
                    Text(r.name, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Hint(r.detail)
                }
            }
        }
    }
}

@Composable
private fun AppPickerDialog(title: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { launcherApps(ctx) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            val list = apps
            if (list == null) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    item {
                        Text(
                            "Détection automatique",
                            fontSize = 16.sp, fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick("") }
                                .padding(vertical = 12.dp)
                        )
                        HorizontalDivider()
                    }
                    items(list) { a ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(a.pkg) }
                                .padding(vertical = 10.dp)
                        ) {
                            Text(a.label, fontSize = 16.sp)
                            Text(a.pkg, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fermer") } }
    )
}

@Composable
private fun IconsSection(draft: Settings, onChange: (Settings) -> Unit) {
    val emojis = remember(draft.customEmojis) { IconKit.parse(draft.customEmojis) }
    SectionCard("Icônes", "Style des icônes météo et icônes de la date / de la ville.") {
        Label("Icônes météo :")
        RadioGroup(IconStyle.entries, draft.iconStyle, { it.label }) { onChange(draft.copy(iconStyle = it)) }
        if (draft.iconStyle == IconStyle.EMOJI) {
            Label("Un émoji par condition :")
            IconKit.KEYS.forEach { (key, name) ->
                var value by remember(key, draft.customEmojis) { mutableStateOf(emojis[key] ?: "") }
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = value,
                        onValueChange = { v ->
                            value = v.take(4)
                            if (value.isNotBlank()) onChange(draft.copy(customEmojis = IconKit.serialize(emojis + (key to value.trim()))))
                        },
                        singleLine = true,
                        modifier = Modifier.width(96.dp),
                        shape = RoundedCornerShape(14.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 20.sp)
                    )
                }
            }
            TonalButton("Revenir aux émojis par défaut", Modifier) { onChange(draft.copy(customEmojis = "")) }
        }
        SmallIconPicker("Icône de la date", draft.dateIcon, listOf("📅", "🗓️", "📆", "⏰")) { onChange(draft.copy(dateIcon = it)) }
        SmallIconPicker("Icône de la ville", draft.pinIcon, listOf("📍", "🏠", "🌍", "🏙️")) { onChange(draft.copy(pinIcon = it)) }
    }
}

@Composable
private fun SmallIconPicker(title: String, value: String, suggestions: List<String>, onPick: (String) -> Unit) {
    var custom by remember(value) { mutableStateOf(if (value == IconKit.HIDDEN) "" else value) }
    Label("$title :")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilterChip(selected = value.isBlank(), onClick = { onPick("") }, label = { Text("Par défaut") })
        FilterChip(selected = value == IconKit.HIDDEN, onClick = { onPick(IconKit.HIDDEN) }, label = { Text("Aucune") })
        suggestions.forEach { e ->
            FilterChip(selected = value == e, onClick = { onPick(e) }, label = { Text(e, fontSize = 18.sp) })
        }
    }
    ButtonRow {
        OutlinedTextField(
            value = custom, onValueChange = { custom = it.take(4) }, singleLine = true,
            modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp),
            placeholder = { Text("Votre émoji") }
        )
        TonalButton("Appliquer", Modifier) { if (custom.isNotBlank()) onPick(custom.trim()) }
    }
}
