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
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.MutableState
import androidx.compose.ui.res.painterResource
import fr.purestudio.horizon.data.InfoItem
import fr.purestudio.horizon.data.Insights
import fr.purestudio.horizon.data.Units
import fr.purestudio.horizon.data.WeatherCodes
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
import fr.purestudio.horizon.R
import fr.purestudio.horizon.data.BgMode
import fr.purestudio.horizon.data.CityResult
import fr.purestudio.horizon.data.ClockTap
import fr.purestudio.horizon.data.ClockFont
import fr.purestudio.horizon.data.Scenery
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
    private val openDetail = mutableStateOf(false)

    companion object {
        const val EXTRA_PAGE = "open_page"
    }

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
        if (!configMode && intent?.getStringExtra(EXTRA_PAGE) == "detail") openDetail.value = true

        setContent {
            HorizonTheme {
                SettingsScreen(
                    initialKind = initialKind,
                    resumeTick = resumeTick,
                    openDetail = openDetail,
                    onApplied = { if (configMode) finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleInstallIntent(intent)
        if (intent.getStringExtra(EXTRA_PAGE) == "detail") openDetail.value = true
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

private val STEP_COLORS = listOf(
    0xFFFFFFFF, 0xFFE46A2E, 0xFFFFC83D, 0xFF5AB4FF, 0xFF4ADE80, 0xFFF472B6, 0xFFA78BFA, 0xFF1B1F27
).map { it.toInt() }
private val TEXT_COLORS = listOf(
    0xFFFFFFFF, 0xFF9E9E9E, 0xFFFFD978, 0xFF8FD6F8, 0xFF9BE7B5, 0xFFFDAEBB, 0xFFE46A2E, 0xFF1B1F27
).map { it.toInt() }

private enum class Page(val icon: Int, val title: String) {
    DETAIL(R.drawable.ic_s_weather, "Météo détaillée"),
    THEMES(R.drawable.ic_s_shapes, "Thèmes"),
    APPEARANCE(R.drawable.ic_s_appearance, "Apparence"),
    CONTENT(R.drawable.ic_s_layout, "Éléments affichés"),
    WEATHER(R.drawable.ic_s_chart, "Météo & prévisions"),
    CLOCK(R.drawable.ic_s_clock, "Heure & date"),
    ICONS(R.drawable.ic_s_sun, "Icônes"),
    STEPS(R.drawable.ic_s_steps, "Podomètre"),
    LOCATION(R.drawable.ic_s_pin, "Localisation"),
    ACTIONS(R.drawable.ic_s_tap, "Actions au clic"),
    SYSTEM(R.drawable.ic_s_system, "Système & mises à jour")
}

private fun hhmm(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))

@Composable
fun SettingsScreen(initialKind: WidgetKind, resumeTick: MutableIntState, openDetail: MutableState<Boolean>, onApplied: () -> Unit) {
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
    val uiPrefs = remember { ctx.getSharedPreferences("horizon_ui", Context.MODE_PRIVATE) }
    var whatsNew by remember { mutableStateOf(uiPrefs.getString("whats_new", "") != "1.1b") }
    LaunchedEffect(openDetail.value) {
        if (openDetail.value) {
            page = Page.DETAIL
            openDetail.value = false
        }
    }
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
            toast(ctx, err ?: "Météo actualisée")
        }
    }

    fun applyNow() {
        val old = saved
        SettingsStore.save(ctx, draft)
        saved = draft
        WidgetUpdater.updateAll(ctx)
        if (old.refreshMinutes != draft.refreshMinutes) WidgetUpdater.schedule(ctx, replace = true)
        if (old.autoUpdate != draft.autoUpdate) Updater.schedule(ctx, draft.autoUpdate)
        fr.purestudio.horizon.widget.StepService.sync(ctx, draft)
        val needRefresh = old.source != draft.source || old.locationMode != draft.locationMode ||
                old.manualLat != draft.manualLat || old.manualLon != draft.manualLon
        if (needRefresh) doRefresh() else toast(ctx, "Widget mis à jour")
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
        fr.purestudio.horizon.widget.StepService.sync(ctx, saved)
        if (draft.locationMode == LocationMode.GPS && !Repository.hasLocationPermission(ctx)) {
            locLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else if (weather == null || System.currentTimeMillis() - Repository.lastSync(ctx) > 20 * 60_000L) {
            doRefresh()
        }
    }

    // Chaque page s'ouvre en haut ; l'accueil retrouve sa position au retour
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    var homeScroll by remember { mutableStateOf(0 to 0) }
    var shownPage by remember { mutableStateOf<Page?>(null) }
    LaunchedEffect(page) {
        if (shownPage == null && page != null) homeScroll = listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        if (page == null) listState.scrollToItem(homeScroll.first, homeScroll.second) else listState.scrollToItem(0)
        shownPage = page
    }

    BackHandler(enabled = page != null) { page = null }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (page != Page.DETAIL) Surface(color = MaterialTheme.colorScheme.background) {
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
                    Icon(painterResource(current.icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                    Text(current.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 10.dp))
                } else {
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Horizon", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Hint("Heure, météo et pas — en un coup d'œil")
                    }
                }
                if (page != Page.DETAIL) FilterChip(
                    selected = showPreview,
                    onClick = { showPreview = !showPreview },
                    label = { Text(if (showPreview) "Aperçu ▴" else "Aperçu ▾") }
                )
            }

            // ---------- Apercu (toujours visible) ----------
            if (showPreview && page != Page.DETAIL) {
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
            LazyColumn(Modifier.fillMaxSize(), state = listState) {
                when (page) {
                    null -> {
                        item {
                            Column(Modifier.padding(horizontal = 16.dp)) {
                                ButtonRow {
                                    TonalButton("Ajouter à l'accueil", Modifier.weight(1f)) {
                                        val mgr = AppWidgetManager.getInstance(ctx)
                                        val cls = WidgetUpdater.providers.getValue(kind)
                                        if (mgr.isRequestPinAppWidgetSupported) {
                                            mgr.requestPinAppWidget(ComponentName(ctx, cls), null, null)
                                        } else toast(ctx, "Ajoutez le widget depuis l'écran d'accueil (appui long → Widgets)")
                                    }
                                    TonalButton(if (refreshing) "Actualisation…" else "Actualiser", Modifier.weight(1f), enabled = !refreshing) {
                                        doRefresh()
                                    }
                                }
                                StatusLine(draft, tick + resumed)
                            }
                        }
                        item { GroupTitle("Météo") }
                        item {
                            val w = weather
                            MenuCard(
                                listOf(
                                    Page.DETAIL to if (w == null) "Prévisions heure par heure et sur 7 jours"
                                    else "${Units.temp(w.temp, draft.tempUnit)} · ${WeatherCodes.label(w.currentCode(), w.isDayNow())} · ${Insights.smart(w, draft)}"
                                )
                            ) { page = it }
                        }
                        item { GroupTitle("Personnaliser") }
                        item {
                            MenuCard(
                                listOf(
                                    Page.THEMES to "${THEMES.size} styles complets, en un appui",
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
                                    Page.STEPS to if (draft.showSteps) "Affiché" else "Masqué"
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

                    // ================= METEO DETAILLEE =================
                    Page.DETAIL -> item {
                        Column { WeatherDetail(weather, draft, tick + resumed, refreshing) { doRefresh() } }
                    }

                    // ================= THEMES =================
                    Page.THEMES -> item { ThemeGrid(draft) { draft = it } }

                    // ================= APPARENCE =================
                    Page.APPEARANCE -> {
                        item {
                            SectionCard("Animations") {
                                SwitchRow(
                                    "Widget animé",
                                    draft.animate,
                                    "Étoiles qui scintillent, pluie, neige, nuages, ligne d'infos qui défile. Désactivez pour économiser un peu de batterie."
                                ) { draft = draft.copy(animate = it) }
                                Hint("Avec le fond « Météo dynamique », le ciel suit aussi l'heure : course du soleil, aube, crépuscule.")
                            }
                        }
                        item {
                            SectionCard("Fond") {
                                listOf(BgMode.DYNAMIC, BgMode.DARK, BgMode.LIGHT, BgMode.AMOLED, BgMode.GLASS, BgMode.ORANGE, BgMode.MATERIAL_YOU).forEach { m ->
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
                                    Label("Décor :")
                                    ChipRow(Scenery.entries, draft.scenery, { it.label }) { draft = draft.copy(scenery = it) }
                                    Hint("Le ciel, les couleurs et les effets suivent toujours la météo réelle et l'heure du jour ou de la nuit.")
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
                                SliderRow("Heure", draft.clockSize, 30f..96f, 1f) { draft = draft.copy(clockSize = it) }
                                SliderRow("Date", draft.dateSize, 10f..26f, 1f) { draft = draft.copy(dateSize = it) }
                                SliderRow("Nom de la ville", draft.citySize, 10f..24f, 1f) { draft = draft.copy(citySize = it) }
                                SliderRow("Température", draft.tempSize, 20f..72f, 1f) { draft = draft.copy(tempSize = it) }
                                SliderRow("Prévisions", draft.forecastSize, 10f..22f, 1f) { draft = draft.copy(forecastSize = it) }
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
                            SwitchRow("Date", draft.showDate) { draft = draft.copy(showDate = it) }
                            SwitchRow("Alarme programmée", draft.showAlarm, "Une cloche et l'heure de la prochaine alarme, à côté de la date") { draft = draft.copy(showAlarm = it) }
                            SwitchRow("Nom de la ville", draft.showCity) { draft = draft.copy(showCity = it) }
                            SwitchRow("Min / max du jour", draft.showMinMax) { draft = draft.copy(showMinMax = it) }
                            SwitchRow("Condition (Ensoleillé…)", draft.showCondition, "Widget 4×3") { draft = draft.copy(showCondition = it) }
                            SwitchRow("Ligne d'infos", draft.showDetails, "Widget 4×3 · résumé intelligent, ressenti, UV…") { draft = draft.copy(showDetails = it) }
                            if (draft.showDetails) {
                                val chosen = InfoItem.parse(draft.infoItems)
                                Hint("Contenu de la ligne (3 éléments conseillés) :")
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    InfoItem.entries.forEach { it2 ->
                                        FilterChip(
                                            selected = it2 in chosen,
                                            onClick = {
                                                val next = if (it2 in chosen) chosen - it2 else chosen + it2
                                                draft = draft.copy(infoItems = InfoItem.serialize(next))
                                            },
                                            label = { Text(it2.label) }
                                        )
                                    }
                                }
                            }
                            SwitchRow("Podomètre", draft.showSteps, "Widgets 4×2 et 4×3") { draft = draft.copy(showSteps = it) }
                            SwitchRow(
                                "Prévisions",
                                draft.forecastMode != ForecastMode.HIDDEN,
                                "Widgets 4×2 et 4×3 · réglages dans Météo & prévisions"
                            ) { on ->
                                draft = draft.copy(forecastMode = if (on) ForecastMode.HOURLY else ForecastMode.HIDDEN)
                            }
                            SwitchRow("Raccourci discret vers les réglages", draft.showSettingsShortcut) { draft = draft.copy(showSettingsShortcut = it) }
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
                                if (draft.forecastMode == ForecastMode.DAYS5) {
                                    Hint("Aujourd'hui et les 4 jours suivants, avec maximum et minimum.")
                                }
                                if (draft.forecastMode == ForecastMode.DAILY) {
                                    Hint("Semaine en cours, du lundi au dimanche. Les jours passés sont estompés.")
                                }
                                if (draft.forecastMode != ForecastMode.HIDDEN) {
                                    SwitchRow("Mettre en avant l'heure en cours / aujourd'hui", draft.highlightFirst) { draft = draft.copy(highlightFirst = it) }
                                }
                                if (draft.forecastMode == ForecastMode.HOURLY) {
                                    SwitchRow("Afficher le risque de pluie", draft.showPrecip, "Pourcentage sous l'heure dès 20 % · widget 4×3") { draft = draft.copy(showPrecip = it) }
                                }
                            }
                        }
                        item {
                            SectionCard("Alertes") {
                                SwitchRow(
                                    "Alerte pluie",
                                    draft.rainAlert,
                                    "Notification quand la pluie, la neige ou l'orage arrive dans les 2 heures"
                                ) {
                                    draft = draft.copy(rainAlert = it)
                                    if (it && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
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
                                TonalButton(if (refreshing) "Actualisation…" else "Actualiser maintenant", enabled = !refreshing) { doRefresh() }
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
                                Label("Police de l'heure")
                                ChipRow(ClockFont.entries, draft.clockFont, { it.label }) { draft = draft.copy(clockFont = it) }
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
                    Page.ICONS -> {
                        item { IconsSection(draft) { draft = it } }
                        item {
                            val ph = remember(resumed) { Insights.moonPhase() }
                            SectionCard("Lune") {
                                SwitchRow(
                                    "Phase de lune réelle",
                                    draft.realMoon,
                                    "Par nuit claire, la lune du widget suit sa vraie phase (icônes en couleur)"
                                ) { draft = draft.copy(realMoon = it) }
                                Hint("Ce soir : ${Insights.moonName(ph)} · éclairée à ${Insights.moonIllumination(ph)} %")
                            }
                        }
                    }

                    // ================= PODOMETRE =================
                    Page.STEPS -> item {
                        val hasSensor = Repository.hasStepSensor(ctx)
                        val hasPerm = remember(tick, resumed) { Repository.hasStepPermission(ctx) }
                        val steps = remember(tick, resumed) { Repository.stepsToday(ctx) }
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
                            if (hasSensor && hasPerm) {
                                SwitchRow(
                                    "Temps réel",
                                    draft.stepsLive,
                                    "Recommandé. Le compteur du widget avance à chaque pas. Affiche une notification permanente discrète et consomme un peu plus de batterie."
                                ) {
                                    draft = draft.copy(stepsLive = it)
                                    if (it && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                val live = remember(tick, resumed) { fr.purestudio.horizon.widget.StepService.running }
                                Hint(
                                    when {
                                        live -> "Temps réel : actif"
                                        draft.stepsLive -> "Temps réel : pas encore démarré — appuyez sur « Appliquer au widget »"
                                        else -> "Temps réel désactivé : le widget n'est mis à jour que de temps en temps, et certains téléphones bloquent ces relevés en arrière-plan"
                                    },
                                    if (live) Color(0xFF16A34A) else MaterialTheme.colorScheme.error
                                )
                                SwitchRow(
                                    "Ignorer les faux pas",
                                    draft.stepsFilter,
                                    "Ne compte qu'à partir de 12 pas enchaînés : les secousses et le téléphone pris en main ne sont plus comptés. Les tout petits déplacements non plus."
                                ) { draft = draft.copy(stepsFilter = it) }
                                val raw = remember(tick, resumed) { Repository.stepsRaw(ctx) }
                                if (raw >= 0) Hint("Capteur du téléphone (brut) : ${NumberFormat.getIntegerInstance(Locale.FRANCE).format(raw)} pas depuis l'allumage.")
                                val lastRead = remember(tick, resumed) { Repository.stepsLastRead(ctx) }
                                Hint(
                                    (if (lastRead > 0) "Dernière lecture du capteur à ${hhmm(lastRead)}. " else "") +
                                            "Le compteur est relevé environ toutes les 15 minutes et à chaque appui dessus ; entre deux relevés, le chiffre affiché est en retard."
                                )
                                TonalButton("Relever maintenant", Modifier) {
                                    scope.launch {
                                        Repository.updateSteps(ctx)
                                        WidgetUpdater.updateAll(ctx)
                                        tick++
                                    }
                                }
                                val hist = remember(tick, resumed) { Repository.stepsHistory(ctx) }
                                Label("7 derniers jours")
                                StepsChart(hist)
                            }
                            Label("Couleur de l'icône")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilterChip(selected = draft.stepsColor == 0, onClick = { draft = draft.copy(stepsColor = 0) }, label = { Text("Comme le texte") })
                                STEP_COLORS.forEach { c ->
                                    val sel = draft.stepsColor == c
                                    Box(
                                        Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color(c))
                                            .border(if (sel) 3.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                            .clickable { draft = draft.copy(stepsColor = c) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            painterResource(R.drawable.ic_s_steps), contentDescription = null,
                                            tint = if (WidgetRenderer.isDark(c)) Color.White else Color(0xFF1B1F27), modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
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
                                if (draft.clockTap == ClockTap.AUTO) {
                                    val det = remember { fr.purestudio.horizon.widget.ClockApps.detect(ctx) }
                                    Hint(
                                        if (det != null) "Horloge détectée : ${appLabel(ctx, det)}"
                                        else "Aucune application Horloge reconnue : choisissez-la avec « Ouvrir une application choisie »",
                                        if (det != null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                                    )
                                }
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
                                            else -> toast(ctx, "Vous avez la dernière version")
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
                                    if (unrestricted) "Batterie : non restreinte" else "Batterie optimisée : le widget peut s'actualiser moins souvent.",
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

    if (whatsNew) {
        AlertDialog(
            onDismissRequest = { uiPrefs.edit().putString("whats_new", "1.1b").apply(); whatsNew = false },
            title = { Text("Nouveautés") },
            text = {
                Column {
                    listOf(
                        "Widget vivant : étoiles qui scintillent, pluie, neige et nuages en mouvement",
                        "Le ciel suit l'heure réelle : course du soleil, aube et crépuscule",
                        "Ligne d'infos qui défile sur le 4×3",
                        "Nouvelle identité visuelle des réglages",
                        "Podomètre : icône nette, couleur au choix",
                        "Météo détaillée, résumé intelligent, lune réelle, alerte pluie"
                    ).forEach { Text("—  $it", fontSize = 15.sp, modifier = Modifier.padding(vertical = 4.dp)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { uiPrefs.edit().putString("whats_new", "1.1b").apply(); whatsNew = false }) { Text("C'est parti") }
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

private class Theme(val name: String, val tagline: String, val apply: (Settings) -> Settings)

private fun base(s: Settings) = s.copy(opacity = 100, autoTextColor = true, stepsColor = 0, cornerRadius = 28)

private val THEMES: List<Theme> = listOf(
    Theme("Horizon", "Ciel réel et montagnes") { s -> base(s).copy(bgMode = BgMode.DYNAMIC, scenery = Scenery.MOUNTAINS, clockFont = ClockFont.MEDIUM, iconStyle = IconStyle.COLOR) },
    Theme("Riviera", "Bord de mer, heure légère") { s -> base(s).copy(bgMode = BgMode.DYNAMIC, scenery = Scenery.SEA, clockFont = ClockFont.LIGHT, iconStyle = IconStyle.COLOR) },
    Theme("Métropole", "Ville, heure condensée") { s -> base(s).copy(bgMode = BgMode.DYNAMIC, scenery = Scenery.CITY, clockFont = ClockFont.CONDENSED, iconStyle = IconStyle.MONO) },
    Theme("Éditorial", "Ciel seul, heure en sérif") { s -> base(s).copy(bgMode = BgMode.DYNAMIC, scenery = Scenery.NONE, clockFont = ClockFont.SERIF, iconStyle = IconStyle.LINE) },
    Theme("Minuit", "Noir profond, trait fin") { s -> base(s).copy(bgMode = BgMode.AMOLED, clockFont = ClockFont.THIN, iconStyle = IconStyle.LINE, cornerRadius = 22) },
    Theme("Néon", "Noir et cyan") { s -> base(s).copy(bgMode = BgMode.AMOLED, clockFont = ClockFont.CONDENSED, iconStyle = IconStyle.LINE, autoTextColor = false, textColor = 0xFF5AE1FF.toInt(), stepsColor = 0xFFF472B6.toInt()) },
    Theme("Papier", "Clair, sérif, sobre") { s -> base(s).copy(bgMode = BgMode.LIGHT, clockFont = ClockFont.SERIF, iconStyle = IconStyle.LINE, cornerRadius = 18) },
    Theme("Verre", "Translucide sur le fond d'écran") { s -> base(s).copy(bgMode = BgMode.GLASS, opacity = 80, clockFont = ClockFont.LIGHT, iconStyle = IconStyle.COLOR) },
    Theme("Affiche", "Heure en gras, orange Pure") { s -> base(s).copy(bgMode = BgMode.ORANGE, clockFont = ClockFont.BLACK, iconStyle = IconStyle.MONO) },
    Theme("Material You", "Couleurs du téléphone") { s -> base(s).copy(bgMode = BgMode.MATERIAL_YOU, clockFont = ClockFont.MEDIUM, iconStyle = IconStyle.MONO) },
    Theme("Invisible", "Texte seul, sans fond") { s -> base(s).copy(bgMode = BgMode.DARK, opacity = 0, clockFont = ClockFont.MEDIUM, iconStyle = IconStyle.COLOR) }
)

@Composable
private fun ThemeGrid(current: Settings, onPick: (Settings) -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Hint("Un thème règle d'un coup le fond, le décor, la police de l'heure et les icônes. Tout reste modifiable ensuite. Les thèmes « ciel réel » suivent la météo et l'heure.")
        THEMES.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { th ->
                    val t = remember(th) { th.apply(Settings()) }
                    val sel = current.bgMode == t.bgMode && current.clockFont == t.clockFont && current.iconStyle == t.iconStyle &&
                            current.scenery == t.scenery && current.opacity == t.opacity && current.autoTextColor == t.autoTextColor
                    val colors = BackgroundRenderer.swatch(ctx, t.bgMode).map { Color(it) }
                    val transparent = t.opacity == 0
                    val ink = when {
                        !t.autoTextColor -> Color(t.textColor)
                        t.bgMode == BgMode.LIGHT -> Color(0xFF1B1F27)
                        else -> Color.White
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .border(
                                if (sel) 2.dp else 1.dp,
                                if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(22.dp)
                            )
                            .background(MaterialTheme.colorScheme.surface)
                            .clickable { onPick(th.apply(current)) }
                            .padding(10.dp)
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(74.dp)
                                .clip(RoundedCornerShape(t.cornerRadius.coerceAtMost(20).dp))
                                .background(
                                    if (transparent) Brush.linearGradient(listOf(Color(0xFF9DB4D6), Color(0xFF51668C)))
                                    else Brush.verticalGradient(colors)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "22:30", color = ink, fontSize = 30.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily(android.graphics.Typeface.create(t.clockFont.family, android.graphics.Typeface.NORMAL))
                            )
                        }
                        Text(th.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, start = 2.dp))
                        Text(th.tagline, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 2.dp))
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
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
                        .border(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) { Icon(painterResource(p.icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp)) }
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
    val warn = !locOk || err.isNotBlank()
    val text = when {
        !locOk -> "Localisation non autorisée — ouvrez « Localisation »"
        err.isNotBlank() -> err
        last == 0L -> "Pas encore de données météo"
        else -> "${Repository.locationName(ctx, s)} · météo à jour à ${hhmm(last)}"
    }
    Hint(text, if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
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
    val styles = listOf(IconStyle.COLOR, IconStyle.MONO, IconStyle.LINE)
    SectionCard("Icônes météo", "Trois styles dessinés pour Horizon.") {
        RadioGroup(styles, if (draft.iconStyle in styles) draft.iconStyle else IconStyle.COLOR, { it.label }) { onChange(draft.copy(iconStyle = it)) }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF16254D))
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            listOf("sun", "partly_day", "cloud", "rain", "storm", "snow", "moon").forEach { key ->
                when (draft.iconStyle) {
                    IconStyle.LINE -> Icon(painterResource(IconKit.lineIcon(key)), null, tint = Color.White, modifier = Modifier.size(28.dp))
                    IconStyle.MONO -> Icon(painterResource(WeatherCodes.iconForKey(key)), null, tint = Color.White, modifier = Modifier.size(28.dp))
                    else -> Image(painterResource(WeatherCodes.iconForKey(key)), null, modifier = Modifier.size(28.dp))
                }
            }
        }
    }
    SectionCard("Icônes de la date et de la ville", "Elles prennent la couleur du texte du widget.") {
        SmallIconPicker("Date", draft.dateIcon, R.drawable.ic_calendar, listOf("v:calendar", "v:clock", "v:sun")) { onChange(draft.copy(dateIcon = it)) }
        SmallIconPicker("Ville", draft.pinIcon, R.drawable.ic_pin, listOf("v:pin", "v:home", "v:globe", "v:nav")) { onChange(draft.copy(pinIcon = it)) }
    }
}

@Composable
private fun SmallIconPicker(title: String, value: String, defaultRes: Int, options: List<String>, onPick: (String) -> Unit) {
    Label(title)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val current = if (value.isBlank() || value == IconKit.HIDDEN || value in options) value else ""
        (listOf("") + options + IconKit.HIDDEN).forEach { opt ->
            val sel = current == opt
            Box(
                Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(if (sel) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .border(
                        if (sel) 2.dp else 1.dp,
                        if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(15.dp)
                    )
                    .clickable { onPick(opt) },
                contentAlignment = Alignment.Center
            ) {
                if (opt == IconKit.HIDDEN) Text("Sans", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else Icon(
                    painterResource(IconKit.SMALL[opt] ?: defaultRes), contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun StepsChart(hist: List<Pair<java.time.LocalDate, Int>>) {
    val max = (hist.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    val nf = NumberFormat.getIntegerInstance(Locale.FRANCE)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        hist.forEachIndexed { i, (day, steps) ->
            val last = i == hist.lastIndex
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (steps >= 1000) "${steps / 1000}k" else "$steps", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(
                    Modifier
                        .padding(top = 2.dp)
                        .fillMaxWidth()
                        .height((6 + 84f * steps / max).dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (last) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer)
                )
                Text(
                    day.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.FRANCE),
                    fontSize = 12.sp, fontWeight = if (last) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
    val today = hist.lastOrNull()?.second ?: 0
    val avg = if (hist.isEmpty()) 0 else hist.sumOf { it.second } / hist.size
    Hint("Aujourd'hui ≈ ${String.format(Locale.FRANCE, "%.1f", today * 0.00075)} km · moyenne ${nf.format(avg)} pas/jour")
}

@Composable
private fun WeatherDetail(w: Weather?, s: Settings, tick: Int, refreshing: Boolean, onRefresh: () -> Unit) {
    val ctx = LocalContext.current
    if (w == null) {
        SectionCard("Pas encore de données") {
            Hint("Autorisez la localisation ou choisissez une ville, puis actualisez.")
            TonalButton(if (refreshing) "Actualisation…" else "Actualiser", enabled = !refreshing) { onRefresh() }
        }
        return
    }
    val isDay = w.isDayNow()
    val code = w.currentCode()
    val scene = remember(tick, code, isDay) { BackgroundRenderer.resolve(ctx, s.copy(bgMode = BgMode.DYNAMIC), w) }
    val today = w.today()
    val hm = DateTimeFormatter.ofPattern("HH:mm")

    // ---------- En-tete ----------
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(scene.colors.map { Color(it) }))
            .padding(22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_s_pin), contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Text(Repository.locationName(ctx, s), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 6.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Text(Units.temp(w.temp, s.tempUnit), color = Color.White, fontSize = 76.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Image(painterResource(WeatherCodes.icon(code, isDay)), contentDescription = null, modifier = Modifier.size(84.dp))
        }
        Text(WeatherCodes.label(code, isDay), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        Text(
            "Ressenti ${Units.temp(w.apparent, s.tempUnit)}" + (today?.let { " · ${Units.temp(it.min, s.tempUnit)} / ${Units.temp(it.max, s.tempUnit)}" } ?: ""),
            color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp
        )
        Spacer(Modifier.height(12.dp))
        Text(
            Insights.smart(w, s), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.16f))
                .padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }

    // ---------- 24 heures ----------
    SectionCard("Prochaines 24 heures") {
        val hours = remember(tick) { w.nextHours(24) }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(hours) { h ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${h.time.hour}h", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Image(painterResource(WeatherCodes.icon(h.code, h.isDay)), contentDescription = null, modifier = Modifier.padding(vertical = 6.dp).size(30.dp))
                    Text(Units.temp(h.temp, s.tempUnit), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text(
                        if (h.precipProb >= 20) "${h.precipProb}%" else " ",
                        fontSize = 12.sp, color = Color(0xFF2F80ED)
                    )
                }
            }
        }
    }

    // ---------- 7 jours ----------
    SectionCard("Prévisions sur 5 jours") {
        val days = remember(tick) { w.upcomingDays(5) }
        val lo = days.minOfOrNull { it.min } ?: 0.0
        val hi = (days.maxOfOrNull { it.max } ?: 1.0).coerceAtLeast(lo + 1.0)
        val todayDate = w.now().toLocalDate()
        days.forEach { d ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (d.date == todayDate) "Aujourd'hui"
                    else d.date.format(DateTimeFormatter.ofPattern("EEE d", Locale.FRANCE)).replaceFirstChar { it.uppercase() },
                    fontSize = 15.sp, fontWeight = if (d.date == todayDate) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier.width(92.dp)
                )
                Image(painterResource(WeatherCodes.icon(d.code, true)), contentDescription = null, modifier = Modifier.size(26.dp))
                Text(
                    if (d.precipProb >= 20) "${d.precipProb}%" else "",
                    fontSize = 12.sp, color = Color(0xFF2F80ED), modifier = Modifier.width(40.dp).padding(start = 6.dp)
                )
                Text(Units.temp(d.min, s.tempUnit), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(34.dp))
                Row(
                    Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.outlineVariant)
                ) {
                    val a = ((d.min - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)
                    val b = ((d.max - d.min) / (hi - lo)).toFloat().coerceIn(0.05f, 1f)
                    val c = (1f - a - b).coerceAtLeast(0f)
                    Spacer(Modifier.weight(a + 0.001f))
                    Box(
                        Modifier
                            .weight(b)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF5AB4FF), Color(0xFFFFB347))))
                    )
                    Spacer(Modifier.weight(c + 0.001f))
                }
                Text(Units.temp(d.max, s.tempUnit), fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.width(38.dp).padding(start = 8.dp))
            }
        }
    }

    // ---------- Tuiles ----------
    val uv = w.uvNow()
    val aqi = remember(tick) { Repository.aqi(ctx) }
    val phase = remember(tick) { Insights.moonPhase() }
    val tiles = listOfNotNull(
        Triple(R.drawable.ic_s_wind, "Vent", "${Units.wind(w.wind, s.windUnit)} ${Insights.windDir(w.windDir)}".trim()),
        if (w.humidity.isNaN()) null else Triple(R.drawable.ic_s_drop, "Humidité", "${w.humidity.toInt()} %"),
        if (uv.isNaN()) null else Triple(R.drawable.ic_s_sun, "Indice UV", "${uv.toInt()} · ${Insights.uvLabel(uv)}"),
        if (aqi < 0) null else Triple(R.drawable.ic_s_leaf, "Qualité de l'air", "$aqi · ${Insights.aqiLabel(aqi)}"),
        today?.sunrise?.let { Triple(R.drawable.ic_s_sunrise, "Lever du soleil", it.format(hm)) },
        today?.sunset?.let { Triple(R.drawable.ic_s_sunset, "Coucher du soleil", it.format(hm)) },
        today?.precipSum?.takeIf { !it.isNaN() }?.let { Triple(R.drawable.ic_s_umbrella, "Pluie aujourd'hui", String.format(Locale.FRANCE, "%.1f mm", it)) },
        if (w.pressure.isNaN()) null else Triple(R.drawable.ic_s_gauge, "Pression", "${w.pressure.toInt()} hPa"),
        Triple(R.drawable.ic_s_moon, Insights.moonName(phase), "Éclairée à ${Insights.moonIllumination(phase)} %")
    )
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (emoji, title, value) ->
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(painterResource(emoji), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                Text(title, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
                            }
                            Text(value, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }

    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        val last = remember(tick) { Repository.lastSync(ctx) }
        Hint("Données Open-Meteo" + if (last > 0) " · mises à jour à ${hhmm(last)}" else "")
        TonalButton(if (refreshing) "Actualisation…" else "Actualiser", enabled = !refreshing) { onRefresh() }
    }
}
