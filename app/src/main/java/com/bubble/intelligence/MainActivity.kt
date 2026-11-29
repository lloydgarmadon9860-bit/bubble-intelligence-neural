package com.bubble.intelligence

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.viewModels
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val bubble: BubbleState by viewModels()
    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    internal fun chooseAssistant() {
        val roles = if (Build.VERSION.SDK_INT >= 29) getSystemService(android.app.role.RoleManager::class.java) else null
        if (Build.VERSION.SDK_INT >= 29 && roles != null && roles.isRoleAvailable(android.app.role.RoleManager.ROLE_ASSISTANT)
            && !roles.isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT)) {
            val request = roles.createRequestRoleIntent(android.app.role.RoleManager.ROLE_ASSISTANT)
            roleRequest.launch(request)
        } else runCatching { startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
    }

    private var overlayPermission by mutableStateOf(false)
    private var pendingEnable = false
    private var actionRequest by mutableIntStateOf(0)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(OPEN_ACTIONS, false)) actionRequest++
    }

    companion object {
        internal const val OPEN_ACTIONS = "com.bubble.intelligence.OPEN_ACTIONS"
    }
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { launchIsland() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra(OPEN_ACTIONS, false)) actionRequest++
        enableEdgeToEdge()
        setContent {
            val dark = darkColorScheme(
                primary = Color(0xff00ffe1), onPrimary = Color(0xff00201d), background = Color(0xff061014),
                onBackground = Color(0xfff5f7ff), surface = Color(0xff102629), onSurface = Color(0xfff5f7ff),
                onSurfaceVariant = Color(0xff9ec4c4), outline = Color(0xff275050)
            )
            val light = lightColorScheme(primary = Color(0xff005f56), surface = Color(0xffe2f4f0),
                background = Color(0xfff5fbfa), outline = Color(0xff4c7976))
            MaterialTheme(colorScheme = if (bubble.light) light else dark) {
                androidx.compose.runtime.CompositionLocalProvider(LocalGlassOpacity provides bubble.glassOpacity / 100f) {
                    BubbleApp(bubble, overlayPermission, ::requestOverlay, ::toggleIsland, actionRequest)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        overlayPermission = Settings.canDrawOverlays(this)
        if (pendingEnable) {
            pendingEnable = false
            if (overlayPermission) toggleIsland(true)
        }
    }

    private fun requestOverlay() {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        if (runCatching { startActivity(intent) }.isFailure) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun toggleIsland(on: Boolean) {
        if (!on) {
            stopService(Intent(this, IslandService::class.java))
        } else if (!Settings.canDrawOverlays(this)) {
            pendingEnable = true
            requestOverlay()
        } else if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            launchIsland()
        }
    }

    private fun launchIsland() {
        if (Settings.canDrawOverlays(this)) startForegroundService(Intent(this, IslandService::class.java))
    }
}

private enum class Page(val cs: String, val en: String) {
    Home("Domů", "Home"), Island("Island", "Island"), Work("Práce", "Work"),
    Memory("Paměť", "Memory"), Settings("Nastavení", "Settings")
}

@Composable private fun BubbleApp(state: BubbleState, permission: Boolean, askOverlay: () -> Unit, island: (Boolean) -> Unit, actionRequest: Int) {
    var page by rememberSaveable { mutableStateOf(Page.Home) }
    var shortcutActions by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(actionRequest) {
        if (actionRequest > 0) {
            page = Page.Home
            shortcutActions = true
        }
    }
    val running by IslandService.running.collectAsState()
    val palette = MaterialTheme.colorScheme
    Surface(color = palette.background) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            listOf(palette.primary.copy(alpha = .085f), Color.Transparent), endY = 880f
        )).windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
            if (!state.onboarded) {
                Onboarding(state)
            } else {
                Column(Modifier.align(Alignment.TopCenter).widthIn(max = 1300.dp).fillMaxSize()) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                        val wide = maxWidth >= 720.dp
                        if (wide) {
                            Row(Modifier.fillMaxSize().padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                Column(Modifier.weight(.75f).verticalScroll(rememberScrollState())) {
                                    Wordmark()
                                    Orb(state, Modifier.fillMaxWidth().height(300.dp))
                                    Text("Intelligence everywhere.", Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                                        color = palette.onSurfaceVariant)
                                    Spacer(Modifier.height(16.dp))
                                    SectionLabel("BUBBLE INTELLIGENCE / NEURAL EDITION")
                                }
                                Column(Modifier.weight(1.25f).fillMaxSize()) {
                                    Screen(page, state, permission, running, askOverlay, island, showOrb = false, shortcutActions = shortcutActions, closeActions = { shortcutActions = false })
                                }
                            }
                        } else {
                            Screen(page, state, permission, running, askOverlay, island, showOrb = true, shortcutActions = shortcutActions, closeActions = { shortcutActions = false })
                        }
                        NeuralEdge(state)
                    }
                    HorizontalDivider(color = palette.outline.copy(alpha = .36f))
                    Row(Modifier.fillMaxWidth().background(palette.surface.copy(alpha = .76f))
                        .padding(horizontal = 5.dp, vertical = 7.dp)) {
                        Page.entries.forEach { tab ->
                            val selected = page == tab
                            val color = if (selected) palette.primary else palette.onSurfaceVariant
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                .clickable { page = tab }.background(if (selected) palette.primary.copy(alpha = .11f)
                                else Color.Transparent).padding(vertical = 7.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Glyph(tab, color)
                                Text(state.tr(tab.cs, tab.en), color = color, fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun Screen(page: Page, state: BubbleState, permission: Boolean, running: Boolean, askOverlay: () -> Unit,
    island: (Boolean) -> Unit, showOrb: Boolean, shortcutActions: Boolean, closeActions: () -> Unit) {
    when (page) {
        Page.Home -> if (shortcutActions) DeviceTools(state, closeActions) else Home(state, showOrb)
        Page.Island -> IslandStudio(state, permission, running, askOverlay, island)
        Page.Work -> WorkspaceTasks(state)
        Page.Memory -> MemoryPage(state)
        Page.Settings -> Preferences(state)
    }
}

@Composable private fun IslandStudio(state: BubbleState, permission: Boolean, running: Boolean,
    askOverlay: () -> Unit, toggleIsland: (Boolean) -> Unit) {
    val settings = state.islandOptions
    val context = LocalContext.current
    val navigation by IslandData.navigation.collectAsState()
    val media by IslandData.playback.collectAsState()
    val charge by IslandData.charging.collectAsState()
    ScrollPage {
        Headline("Island Studio", state.tr("Kompaktní lišta a živé aktivity", "Compact bar and live activities"))
        CardPanel {
            Toggle(state.tr("Zobrazit Bubble Island", "Show Bubble Island"),
                state.tr("Klepnutím rozbalíš. Podržením vypneš.", "Tap to expand. Hold to turn off."),
                running, toggleIsland)
            if (!permission) OutlinedButton(onClick = askOverlay) {
                Text(state.tr("Povolit zobrazení nad aplikacemi", "Allow display over apps"))
            }
            Toggle(state.tr("Skrýt bez aktivity", "Hide when idle"),
                state.tr("Zobrazí se při nabíjení, odpočtu nebo další povolené aktivitě.",
                    "Appears for charging, countdowns or another enabled activity."),
                settings.hideIdle) { state.islandOption("islandHideIdle", it) }
        }
        CardPanel {
            SectionLabel(state.tr("ŽIVÉ AKTIVITY", "LIVE ACTIVITIES"))
            Toggle(state.tr("Nabíjení", "Charging"),
                charge?.let { "$it %" } ?: state.tr("Používá stav baterie Androidu.", "Uses Android battery state."),
                settings.battery) { state.islandOption("islandCharge", it) }
            Toggle(state.tr("Časovač Bubble", "Bubble timer"),
                state.tr("Odpočet spuštěný na domovské kartě Bubble.", "Uses a countdown started from Bubble Home."),
                settings.timer) { state.islandOption("islandTimer", it) }
            Toggle(state.tr("Hudba", "Music"),
                media?.title ?: state.tr("Vyžaduje přístup k oznámením.", "Requires notification access."),
                settings.media) { state.islandOption("islandMedia", it) }
            Toggle(state.tr("Navigační orb", "Navigation orb"),
                navigation?.let { nav ->
                    nav.provider + (nav.distance?.let { " · $it" }
                        ?: state.tr(" · vzdálenost nedostupná", " · distance unavailable"))
                } ?: state.tr("Google Maps, Waze a Mapy.com podle dostupných údajů.", "Google Maps, Waze and Mapy.com when data is available."),
                settings.navigation) { state.islandOption("islandNavigation", it) }
            if (settings.media || settings.navigation) {
                Text(state.tr("Bubble používá oznámení jen pro zapnutou hudbu a navigaci. Obsah neukládá.",
                    "Bubble uses notifications for enabled music and navigation features. Content is never saved."),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                OutlinedButton(onClick = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                }) { Text(state.tr("Přístup k oznámením", "Notification access")) }
            }
        }
        CardPanel {
            SectionLabel(state.tr("VZHLED A UMÍSTĚNÍ", "STYLE AND PLACEMENT"))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Black", "Glass", "Spectral").forEach { style ->
                    FilterChip(settings.style == style, { state.islandStyle(style) }, { Text(style) })
                }
            }
            Text(state.tr("Velikost", "Size") + " · ${settings.size} %")
            Slider(settings.size.toFloat(), { state.islandOption("islandSize", it.roundToInt()) }, valueRange = 85f..115f)
            Text(state.tr("Vodorovný posun", "Horizontal offset") + " · ${settings.offset} dp")
            Slider(settings.offset.toFloat(), { state.islandOption("islandOffset", it.roundToInt()) }, valueRange = -80f..80f)
            Text(state.tr("Krytí", "Opacity") + " · ${settings.opacity} %")
            Slider(settings.opacity.toFloat(), { state.islandOption("islandOpacity", it.roundToInt()) }, valueRange = 50f..100f)
        }
    }
}

@Composable private fun Home(state: BubbleState, showOrb: Boolean) {
    var vision by rememberSaveable { mutableStateOf(false) }
    var agent by rememberSaveable { mutableStateOf(false) }
    if (agent) {
        AgentCenter(state) { agent = false }
        return
    }
    if (vision) {
        LiveVision(state) { vision = false }
        return
    }
    var circle by rememberSaveable { mutableStateOf(false) }
    var actions by rememberSaveable { mutableStateOf(false) }
    if (actions) {
        DeviceTools(state) { actions = false }
        return
    }
    if (circle) {
        CircleTools(state) { circle = false }
        return
    }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Wordmark()
            if (showOrb) Orb(state, Modifier.fillMaxWidth().height(228.dp))
            if (state.turns.isEmpty()) {
                Text(state.tr("S čím ti pomůžu?", "How can I help?"), fontSize = 32.sp,
                    fontWeight = FontWeight.SemiBold, letterSpacing = (-1.2).sp, lineHeight = 36.sp)
                Text("Intelligence everywhere.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SectionLabel(state.tr(state.visualMode.cs, state.visualMode.en))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { circle = true }) { Text("Circle") }
                OutlinedButton(onClick = { vision = true }) { Text("Live Vision") }
                OutlinedButton(onClick = { agent = true }) { Text("Agent Center") }
                OutlinedButton(onClick = { actions = true }) { Text(state.tr("Akce zařízení", "Device actions")) }
            }
            LocalSpeechButton(state)
            SectionLabel(state.tr("MÍSTNÍ PŘÍKAZY", "LOCAL COMMANDS"))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                OutlinedButton(onClick = { state.send(state.tr("/pomoc", "/help")) }) { Text(state.tr("Příkazy", "Commands")) }
                OutlinedButton(onClick = { state.send(state.tr("/čas", "/time")) }) { Text(state.tr("Čas", "Time")) }
                OutlinedButton(onClick = { state.draft = "/calc " }) { Text(state.tr("Výpočet", "Calculate")) }
                OutlinedButton(onClick = { state.send("/timer 5") }) { Text(state.tr("Časovač · 5 min", "Timer · 5 min")) }
            }
            state.timerSeconds?.let { remaining ->
                CardPanel {
                    SectionLabel(state.tr("ČASOVAČ", "TIMER"))
                    Text(if (remaining == 0) state.tr("Čas vypršel", "Time is up")
                        else "%d:%02d".format(remaining / 60, remaining % 60), fontSize = 24.sp)
                    TextButton(onClick = state::cancelTimer) { Text(state.tr("Zavřít časovač", "Dismiss timer")) }
                }
            }
            state.turns.forEach { turn ->
                CardPanel {
                    SectionLabel(turn.prompt)
                    androidx.compose.foundation.text.selection.SelectionContainer { Text(turn.result) }
                }
            }
            if (state.turns.isNotEmpty()) TextButton(onClick = state::clear) {
                Text(state.tr("Vymazat historii příkazů", "Clear command history"))
            }
        }
        LaunchedEffect(state.turns.lastOrNull()) {
            if (state.turns.isNotEmpty()) scroll.animateScrollTo(scroll.maxValue)
        }
        Row(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = state.draft, onValueChange = { state.draft = it.take(6000) },
                modifier = Modifier.weight(1f), shape = RoundedCornerShape(18.dp), maxLines = 4,
                placeholder = { Text(state.tr("Napiš Bubble…", "Type to Bubble…")) })
            Button(onClick = { state.send() }, enabled = state.draft.isNotBlank(),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                Text(state.tr("Spustit", "Run"))
            }
        }
    }
}

@Composable private fun MemoryPage(state: BubbleState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by rememberSaveable { mutableStateOf(false) }
    var editId by rememberSaveable { mutableStateOf<Long?>(null) }
    var draft by rememberSaveable { mutableStateOf("") }
    var remove by remember { mutableStateOf<Long?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var exported by remember { mutableStateOf<Boolean?>(null) }
    var memoryQuery by rememberSaveable { mutableStateOf("") }
    var review by rememberSaveable { mutableStateOf(false) }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null && state.vaultEnabled) {
            val data = state.memoryNotes.joinToString("\n\n") { it.text }
            scope.launch {
                exported = withContext(Dispatchers.IO) {
                    runCatching {
                        val output = checkNotNull(context.contentResolver.openOutputStream(uri, "w"))
                        output.use { it.write(data.encodeToByteArray()) }
                    }.isSuccess
                }
            }
        }
    }
    ScrollPage {
        Headline(state.tr("Paměť", "Memory"), state.tr("Šifrované poznámky v zařízení", "Encrypted on-device notes"))
        CardPanel {
            Toggle(state.tr("Zapnout trezor", "Enable vault"),
                state.tr("Ukládá pouze poznámky, které zadáš ručně.", "Stores notes you add yourself."),
                state.vaultEnabled, state::toggleVault)
            if (state.vaultEnabled) {
                OutlinedButton(onClick = {
                    editId = null
                    draft = ""
                    editing = true
                }, enabled = !state.vaultBusy) { Text(state.tr("Nová poznámka", "New note")) }
                if (state.memoryNotes.isNotEmpty()) {
                    TextButton(onClick = { saveFile.launch("Bubble-Memory.txt") }, enabled = !state.vaultBusy) {
                        Text(state.tr("Exportovat jako čitelný text", "Export as readable text"))
                    }
                }
                exported?.let { ok ->
                    Text(if (ok) state.tr("Export uložen.", "Export saved.") else state.tr("Export selhal.", "Export failed."))
                }
            }
            TextButton(onClick = { remove = null; confirm = true }, enabled = !state.vaultBusy) {
                Text(state.tr("Smazat celý trezor", "Delete entire vault"))
            }
            if (state.vaultError) Text(state.tr("Trezor se nepodařilo načíst nebo změnit.", "Could not read or change the vault."))
        }
        if (state.vaultEnabled && state.memoryNotes.isNotEmpty()) {
            OutlinedTextField(memoryQuery, { memoryQuery = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text(state.tr("Hledat v poznámkách", "Search notes")) })
            OutlinedButton(onClick = { review = true }) { Text("Memory Dream") }
        }
        state.memoryNotes.filter { it.text.contains(memoryQuery.trim(), ignoreCase = true) }.forEach { note ->
            CardPanel {
                Text(note.text, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                val date = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT,
                    if (state.czech) java.util.Locale.forLanguageTag("cs-CZ") else java.util.Locale.US)
                Text(date.format(java.util.Date(note.edited)), fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row {
                    TextButton(onClick = { editId = note.id; draft = note.text; editing = true },
                        enabled = !state.vaultBusy) { Text(state.tr("Upravit", "Edit")) }
                    TextButton(onClick = { remove = note.id; confirm = true },
                        enabled = !state.vaultBusy) { Text(state.tr("Smazat", "Delete")) }
                }
            }
        }
        CardPanel {
            SectionLabel(state.tr("DOČASNÁ RELACE", "TEMPORARY SESSION"))
            OutlinedButton(onClick = state::clear, enabled = state.turns.isNotEmpty()) {
                Text(state.tr("Vymazat historii příkazů", "Clear command history"))
            }
        }
    }
    if (review && state.vaultEnabled) {
        val groups = state.memoryNotes.groupBy { it.text.trim().replace(Regex("\\s+"), " ").lowercase(java.util.Locale.ROOT) }
            .values.filter { it.size > 1 }
        AlertDialog(onDismissRequest = { review = false }, title = { Text("Memory Dream") }, text = {
            Column {
                Text(state.tr("Skupiny duplicit: ${groups.size}", "Duplicate groups: ${groups.size}"))
                groups.take(5).forEach { duplicates ->
                    Text("${duplicates.size}× · ${duplicates.first().text.take(85)}")
                }
                if (groups.isNotEmpty()) Text(state.tr("Odstranění ponechá nejnovější poznámku z každé skupiny.",
                    "Removing duplicates keeps the newest note in each group."))
            }
        }, confirmButton = {
            if (groups.isNotEmpty()) TextButton(enabled = !state.vaultBusy, onClick = {
                state.removeDuplicates(groups.flatMap { notes -> notes.drop(1).map(MemoryNote::id) })
                review = false
            }) { Text(state.tr("Odstranit duplicity", "Remove duplicates")) }
        }, dismissButton = { TextButton(onClick = { review = false }) { Text(state.tr("Zavřít", "Close")) } })
    }
    if (editing) AlertDialog(onDismissRequest = { if (!state.vaultBusy) editing = false },
        title = { Text(state.tr("Poznámka", "Note")) },
        text = {
            Column {
                OutlinedTextField(draft, { draft = it.take(4000) }, minLines = 3, maxLines = 7,
                    label = { Text(state.tr("Obsah poznámky", "Note content")) })
                if (state.vaultError) Text(state.tr("Uložení se nepodařilo.", "Could not save."))
            }
        },
        confirmButton = {
            TextButton(onClick = { state.saveMemory(editId, draft) { editing = false } },
                enabled = !state.vaultBusy && draft.isNotBlank()) { Text(state.tr("Uložit", "Save")) }
        },
        dismissButton = { TextButton(onClick = { editing = false }, enabled = !state.vaultBusy) { Text(state.tr("Zrušit", "Cancel")) } })
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(if (remove == null) state.tr("Smazat celý trezor?", "Delete entire vault?")
            else state.tr("Smazat poznámku?", "Delete note?")) },
        confirmButton = { TextButton(onClick = { state.deleteMemory(remove); confirm = false }) { Text(state.tr("Smazat", "Delete")) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(state.tr("Zrušit", "Cancel")) } })
}

@Composable private fun VoiceStudio(state: BubbleState, back: () -> Unit) {
    val context = LocalContext.current
    var ready by remember { mutableStateOf<Boolean?>(null) }
    var voice by remember { mutableStateOf<OfflineVoice?>(null) }
    var error by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        val audio = OfflineVoice(context, onReady = { ready = it }, onSpeaking = { speaking ->
            state.visualMode = if (speaking) VisualMode.Speaking else VisualMode.Idle
        })
        voice = audio
        onDispose { audio.close(); state.visualMode = VisualMode.Idle }
    }
    ScrollPage {
        TextButton(onClick = back) { Text(state.tr("Zpět do nastavení", "Back to Settings")) }
        Headline("Voice Studio", state.tr("Ukázky používají nainstalované offline hlasy Androidu.",
            "Previews use installed offline Android voices."))
        AndroidView(factory = { GlassOrb(it) }, modifier = Modifier.fillMaxWidth().height(182.dp), update = {
            it.voiceStudio = true
            it.accent = state.voiceProfile.tint.toInt()
            it.frameLimit = if (state.eco) 30 else 60
        })
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            VoiceProfile.entries.forEach { profile ->
                FilterChip(state.voiceProfile == profile, { state.chooseVoiceProfile(profile); error = false },
                    { Text(profile.name) }, leadingIcon = {
                        Box(Modifier.size(10.dp).background(Color(profile.tint), CircleShape))
                    })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(state.czech, { state.language(true); error = false }, { Text("Čeština") })
            FilterChip(!state.czech, { state.language(false); error = false }, { Text("English") })
        }
        Text(state.tr("Rychlost řeči", "Speech speed") + " · ${state.voiceSpeed} %")
        Slider(state.voiceSpeed.toFloat(), { state.changeVoiceSpeed(it.roundToInt()) }, valueRange = 50f..150f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = {
                val text = state.tr("Ahoj, já jsem Bubble. Tohle je hlasový profil ${state.voiceProfile.name}.",
                    "Hello, I'm Bubble. This is the ${state.voiceProfile.name} voice profile.")
                error = voice?.speak(text, state.czech, state.voiceProfile, state.voiceSpeed / 100f) != true
            }, enabled = ready == true) { Text(state.tr("Přehrát ukázku", "Play preview")) }
            TextButton(onClick = { voice?.stop() }) { Text(state.tr("Zastavit", "Stop")) }
        }
        if (ready == false || error) Text(state.tr("Offline hlas pro tento jazyk není nainstalovaný.",
            "An offline voice for this language isn't installed."))
    }
}

@Composable private fun Preferences(state: BubbleState) {
    val context = LocalContext.current
    var studio by rememberSaveable { mutableStateOf(false) }
    var about by rememberSaveable { mutableStateOf(false) }
    if (about) {
        ScrollPage {
            TextButton(onClick = { about = false }) { Text(state.tr("Zpět", "Back")) }
            Headline("Bubble Intelligence", "0.1 Developer Preview · Neural Edition")
            Text("Intelligence everywhere.")
            Text(state.tr("Vývojář · Bubble", "Developer · Bubble"))
            OutlinedButton(onClick = {
                val releases = Uri.parse("https://github.com/lloydgarmadon9860-bit/bubble-intelligence-neural/releases")
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, releases)) }
            }) { Text(state.tr("Otevřít vydání na GitHubu", "Open GitHub releases")) }
        }
        return
    }
    var privacy by rememberSaveable { mutableStateOf(false) }
    if (privacy) {
        PrivacyCenter(state) { privacy = false }
        return
    }
    if (studio) {
        AvatarStudio(state) { studio = false }
        return
    }
    var lab by rememberSaveable { mutableStateOf(false) }
    var voice by rememberSaveable { mutableStateOf(false) }
    if (voice) {
        VoiceStudio(state) { voice = false }
        return
    }
    if (lab) {
        Lab(state) { lab = false }
        return
    }
    ScrollPage {
        Headline(state.tr("Nastavení", "Settings"), "Bubble Intelligence · 0.1 Neural Edition")
        CardPanel {
            SectionLabel("INTELLIGENCE ENGINE")
            Text(state.tr("Místní příkazy fungují offline.", "Local commands work offline."))
            Text(state.tr("Gemini a Gemini Live · blokováno podmínkami služby.",
                "Gemini and Gemini Live · blocked by provider terms."),
                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
        }
        CardPanel {
            SectionLabel(state.tr("ZAŘÍZENÍ", "DEVICE"))
            Toggle("Čeština", "Čeština / English", state.czech, state::language)
            Toggle(state.tr("Světlý režim", "Light mode"), state.tr("Barevné schéma aplikace", "App color scheme"),
                state.light, state::theme)
            Toggle("Eco Mode", state.tr("Orb vykresluje nejvýše 30 snímků za sekundu.",
                "Limits orb drawing to 30 frames per second."), state.eco, state::power)
            OutlinedButton(onClick = { (context as? MainActivity)?.chooseAssistant() }) {
                Text(state.tr("Výchozí systémová asistentka", "Default system assistant"))
            }
            OutlinedButton(onClick = { studio = true }) { Text("Avatar & Theme Studio") }
            OutlinedButton(onClick = { privacy = true }) { Text(state.tr("Centrum soukromí", "Privacy Center")) }
            OutlinedButton(onClick = { voice = true }) { Text("Voice Studio") }
            OutlinedButton(onClick = { lab = true }) { Text("Bubble Lab") }
            OutlinedButton(onClick = { about = true }) { Text(state.tr("Informace a aktualizace", "About and updates")) }
            TextButton(onClick = { state.onboarding(false) }) {
                Text(state.tr("Spustit průvodce", "Open setup guide"))
            }
        }
    }
}

@Composable private fun Onboarding(state: BubbleState) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var formed by remember { mutableStateOf(false) }
    val growth by animateFloatAsState(if (formed) 1f else .28f, label = "orb entry",
        animationSpec = androidx.compose.animation.core.tween(950))
    LaunchedEffect(Unit) { formed = true }
    val guide = listOf(
        "Welcome to Bubble Intelligence" to "Intelligence everywhere.",
        "Meet Bubble" to state.tr("Skleněný orb a místní příkazy.", "A glass orb and local commands."),
        "Your Voice" to state.tr("Voice Studio přehraje sedm profilů pomocí místních hlasů Androidu.", "Voice Studio previews seven profiles using local Android voices."),
        "Your Island" to state.tr("Zapni plovoucí orb v Island Studio, až ho budeš potřebovat.", "Enable the floating orb in Island Studio when you need it."),
        "Hey Bubble" to state.tr("V této verzi aktivuješ Bubble klepnutím na ikonu nebo plovoucí orb.", "In this release, open Bubble by tapping its icon or the floating orb."),
        "Intelligence Engine" to state.tr("Místní příkazy pracují přímo v telefonu.", "Local commands run on your phone."),
        "Privacy & Permissions" to state.tr("Bubble požádá o oprávnění až při zapnutí systémového orbu.", "Bubble asks for permission when you turn on the system orb."),
        "Ready" to state.tr("Bubble Intelligence Neural Edition je připravená.", "Bubble Intelligence Neural Edition is ready.")
    )
    Column(Modifier.fillMaxSize().widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(24.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            SectionLabel("BUBBLE / ${(step + 1).toString().padStart(2, '0')} · 08")
            TextButton(onClick = { state.language(!state.czech) }) { Text(if (state.czech) "English" else "Čeština") }
        }
        Orb(state, Modifier.fillMaxWidth().height(235.dp).scale(growth).alpha(growth), studio = step == 2)
        Headline(guide[step].first, guide[step].second)
        if (step == 2) Row(Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf(0xff77da94, 0xfffdcf5b, 0xfffa973f, 0xfffc6579, 0xfffd83ce, 0xffbd93ff, 0xff5ebfff)
                .forEach { color -> Box(Modifier.size(16.dp).clip(CircleShape).background(Color(color))) }
        }
        Spacer(Modifier.height(24.dp))
        Button(onClick = { if (step == guide.lastIndex) state.onboarding(true) else step++ },
            modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Text(if (step == guide.lastIndex) state.tr("Otevřít Bubble", "Open Bubble")
                else state.tr("Pokračovat", "Continue"))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { step-- }, enabled = step > 0) { Text(state.tr("Zpět", "Back")) }
            TextButton(onClick = { state.onboarding(true) }) { Text(state.tr("Přeskočit", "Skip")) }
        }
    }
}

private data class Module(val number: Int, val name: String, val version: String, val status: String,
    val core: String, val detail: String, val requirements: String, val compatibility: String, val verification: String)

@Composable private fun Lab(state: BubbleState, back: () -> Unit) {
    val context = LocalContext.current
    val modules = remember {
        context.assets.open("modules.tsv").bufferedReader().useLines { lines ->
            lines.map { row ->
                val s = row.split('\t')
                Module(s[0].toInt(), s[1], s[2], s[3], s[4], s[5], s[6], s[7], s[8])
            }.toList()
        }
    }
    var filter by rememberSaveable { mutableStateOf("") }
    var detail by remember { mutableStateOf<Module?>(null) }
    var orb by remember { mutableStateOf<GlassOrb?>(null) }
    var stats by remember { mutableStateOf("") }
    LaunchedEffect(orb, state.czech) {
        var then = android.os.SystemClock.elapsedRealtime()
        var cpu = Process.getElapsedCpuTime()
        val power = context.getSystemService(android.os.PowerManager::class.java)
        while (true) {
            delay(1000)
            val now = android.os.SystemClock.elapsedRealtime()
            val currentCpu = Process.getElapsedCpuTime()
            val percent = (100.0 * (currentCpu - cpu) / (now - then).coerceAtLeast(1)).roundToInt()
            val ram = Debug.getPss() / 1024
            val fps = orb?.measuredFps?.toString() ?: "—"
            val thermal = if (Build.VERSION.SDK_INT >= 29) power.currentThermalStatus.toString() else "—"
            stats = "$fps FPS · ${orb?.renderer ?: "—"} · $ram MiB PSS · $percent% CPU / 1 core · Thermal $thermal"
            then = now
            cpu = currentCpu
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        TextButton(onClick = back) { Text(state.tr("Zpět do nastavení", "Back to Settings")) }
        Headline("Bubble Lab", state.tr("${modules.size} modulů ve vývojovém registru", "${modules.size} modules in the development registry"))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Orb(state, Modifier.size(50.dp)) { orb = it }
            Column(Modifier.padding(start = 7.dp)) {
                Text(stats, fontSize = 12.sp)
                Text(state.tr("Gemini · blokováno", "Gemini · blocked"), fontSize = 12.sp)
            }
        }
        OutlinedTextField(filter, { filter = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(state.tr("Hledat podle názvu nebo čísla", "Search by name or number")) })
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(modules.filter { it.name.contains(filter.trim(), true) || it.number.toString().contains(filter.trim()) },
                key = { it.number }) { module ->
                Row(Modifier.fillMaxWidth().clickable { detail = module }.padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${module.number} · ${module.name}", Modifier.weight(1f), fontSize = 14.sp)
                    Text(module.status, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = .26f))
            }
        }
    }
    detail?.let { module ->
        AlertDialog(onDismissRequest = { detail = null },
            title = { Text("${module.number} · ${module.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("${module.status} · ${module.version}")
                    Text(module.detail)
                    Text(state.tr("Jádro a závislosti", "Core and dependencies") + " · ${module.core}")
                    Text(state.tr("Oprávnění a podmínky", "Permissions and requirements") + " · ${module.requirements}")
                    Text(state.tr("Kompatibilita a dostupnost", "Compatibility and availability") + " · ${module.compatibility}")
                    Text(state.tr("Ověření", "Verification") + " · ${module.verification}")
                }
            },
            confirmButton = { TextButton(onClick = { detail = null }) { Text("OK") } })
    }
}

@Composable internal fun ScrollPage(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable private fun Wordmark() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(27.dp).border(1.3.dp, MaterialTheme.colorScheme.primary, CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = .12f), CircleShape))
        Text("Bubble Intelligence", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
    }
}

@Composable internal fun Headline(title: String, subtitle: String) {
    Text(title, fontSize = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1.1).sp, lineHeight = 37.sp)
    Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
}

@Composable private fun SectionLabel(value: String) {
    Text(value, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp,
        color = MaterialTheme.colorScheme.primary)
}

@Composable internal fun CardPanel(content: @Composable ColumnScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    Surface(Modifier.fillMaxWidth().border(1.dp, scheme.outline.copy(alpha = .48f), shape),
        color = scheme.surface.copy(alpha = LocalGlassOpacity.current), shape = shape) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable private fun Toggle(title: String, detail: String, checked: Boolean, update: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, update)
    }
}

@Composable private fun Orb(state: BubbleState, modifier: Modifier, studio: Boolean = false,
    created: (GlassOrb) -> Unit = {}) {
    val context = LocalContext.current
    val power = remember { context.getSystemService(android.os.PowerManager::class.java) }
    var throttled by remember { mutableStateOf(false) }
    LaunchedEffect(power) {
        while (true) {
            throttled = power.isPowerSaveMode || (Build.VERSION.SDK_INT >= 29 &&
                power.currentThermalStatus >= android.os.PowerManager.THERMAL_STATUS_MODERATE)
            delay(2500)
        }
    }
    AndroidView(factory = { GlassOrb(it).apply { interactive = true }.also(created) }, modifier = modifier, update = {
        val quality = if (state.eco || throttled) GraphicsQuality.Eco else state.quality
        it.working = state.visualMode != VisualMode.Idle || (state.timerSeconds ?: 0) > 0
        it.voiceStudio = studio
        it.frameLimit = quality.fps
        it.particles = quality.particles
        it.intensity = state.neon / 100f
        it.signal = state.speechLevel
        it.reducedMotion = state.reducedMotion
        it.accent = state.visualMode.tint
    })
}

private val LocalGlassOpacity = androidx.compose.runtime.staticCompositionLocalOf { .65f }

@Composable private fun AvatarStudio(state: BubbleState, back: () -> Unit) {
    ScrollPage {
        TextButton(onClick = back) { Text(state.tr("Zpět", "Back")) }
        Headline("Avatar & Theme Studio", state.tr("Uprav výkon, pohyb a intenzitu záře.", "Adjust performance, motion and glow."))
        Box(Modifier.fillMaxWidth()) {
            Orb(state, Modifier.fillMaxWidth().height(220.dp))
            NeuralEdge(state, Modifier.matchParentSize())
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GraphicsQuality.entries.forEach { quality ->
                FilterChip(state.quality == quality, { state.chooseQuality(quality); state.power(false) }, { Text(quality.name) })
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EdgeStyle.entries.forEach { edge ->
                FilterChip(selected = state.edgeStyle == edge, onClick = { state.chooseEdgeStyle(edge) }, label = { Text(edge.name) })
            }
        }
        var preview by remember { mutableStateOf(false) }
        DisposableEffect(Unit) { onDispose { state.visualMode = VisualMode.Idle } }
        OutlinedButton(onClick = {
            preview = !preview
            state.visualMode = if (preview) VisualMode.Success else VisualMode.Idle
        }) { Text(state.tr("Náhled Neural Edge", "Preview Neural Edge")) }
        Text(state.tr("Intenzita neonu", "Neon intensity") + " · ${state.neon} %")
        Slider(state.neon.toFloat(), { state.adjustNeon(it.roundToInt()) }, valueRange = 0f..100f)
        Text(state.tr("Krytí skla", "Glass opacity") + " · ${state.glassOpacity} %")
        Slider(state.glassOpacity.toFloat(), { state.adjustGlassOpacity(it.roundToInt()) }, valueRange = 35f..100f)
        Toggle(state.tr("Snížený pohyb", "Reduced motion"), state.tr("Zastaví dekorativní animace.", "Pauses decorative animations."),
            state.reducedMotion, state::setMotion)
    }
}

@Composable private fun PrivacyCenter(state: BubbleState, back: () -> Unit) {
    val context = LocalContext.current
    ScrollPage {
        val askNotice = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            state.toggleTimerNotifications(granted)
        }
        TextButton(onClick = back) { Text(state.tr("Zpět", "Back")) }
        Headline(state.tr("Centrum soukromí", "Privacy Center"),
            state.tr("Mikrofon a kamera se zapínají jen po tvém pokynu.", "Microphone and camera start only when you ask."))
        Toggle(state.tr("Upozornění na konci časovače", "Timer completion notifications"),
            state.tr("Bubble může připomenout konec místního odpočtu.", "Bubble can notify you when a local timer finishes."),
            state.proactiveTimers) { enabled ->
            if (enabled && Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                askNotice.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else state.toggleTimerNotifications(enabled)
        }
        OutlinedButton(onClick = {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        }) { Text(state.tr("Otevřít oprávnění Androidu", "Open Android permissions")) }
        OutlinedButton(onClick = {
            context.stopService(Intent(context, ScreenCaptureService::class.java))
            ScreenCaptureService.state.value = CaptureState.Idle
        }) { Text(state.tr("Zastavit snímání a zahodit snímek", "Stop capture and discard frame")) }
        OutlinedButton(onClick = state::clear) { Text(state.tr("Smazat historii relace", "Clear session history")) }
        var confirm by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { confirm = true }, enabled = !state.vaultBusy) {
            Text(state.tr("Smazat všechny poznámky", "Delete all notes"))
        }
        if (confirm) AlertDialog(onDismissRequest = { confirm = false },
            title = { Text(state.tr("Smazat všechny poznámky?", "Delete all notes?")) },
            confirmButton = { TextButton(onClick = { state.deleteMemory(null); confirm = false }) { Text(state.tr("Smazat", "Delete")) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(state.tr("Zrušit", "Cancel")) } })
        if (state.vaultError) Text(state.tr("Operace s pamětí selhala.", "The memory operation failed."))
        var reset by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { reset = true }) { Text(state.tr("Resetovat všechna data Bubble", "Reset all Bubble data")) }
        if (reset) AlertDialog(onDismissRequest = { reset = false },
            title = { Text(state.tr("Resetovat Bubble?", "Reset Bubble?")) },
            text = { Text(state.tr("Smaže poznámky, rutiny, úkoly a nastavení uložené v aplikaci. Android pak Bubble zavře.",
                "This deletes notes, routines, tasks and settings saved by Bubble. Android then closes the app.")) },
            dismissButton = { TextButton(onClick = { reset = false }) { Text(state.tr("Zrušit", "Cancel")) } },
            confirmButton = { TextButton(onClick = {
                reset = false
                context.getSystemService(android.app.ActivityManager::class.java).clearApplicationUserData()
            }) { Text(state.tr("Resetovat", "Reset")) } })
    }
}

@Composable private fun Glyph(page: Page, color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val d = size.width
        val line = Stroke(width = d*.08f, cap = StrokeCap.Round)
        fun point(x: Float, y: Float) = Offset(d*x, d*y)
        when (page) {
            Page.Home -> {
                drawCircle(color, d*.35f, style = line)
                drawLine(color, point(.23f,.59f), point(.74f,.43f), line.width, StrokeCap.Round)
            }
            Page.Island -> drawRoundRect(color, topLeft = point(.12f,.29f),
                size = androidx.compose.ui.geometry.Size(d*.76f,d*.42f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(d*.20f), style = line)
            Page.Work -> {
                drawRoundRect(color, topLeft = point(.13f,.18f), size = androidx.compose.ui.geometry.Size(d*.74f,d*.53f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(d*.08f), style = line)
                drawLine(color, point(.34f,.86f), point(.66f,.86f), line.width, StrokeCap.Round)
            }
            Page.Memory -> {
                drawCircle(color, d*.11f, point(.50f,.20f), style = line)
                drawCircle(color, d*.11f, point(.24f,.75f), style = line)
                drawCircle(color, d*.11f, point(.76f,.75f), style = line)
                drawPath(Path().apply {
                    moveTo(d*.45f,d*.32f); lineTo(d*.30f,d*.62f)
                    moveTo(d*.55f,d*.32f); lineTo(d*.70f,d*.62f)
                    moveTo(d*.37f,d*.75f); lineTo(d*.63f,d*.75f)
                }, color, style = line)
            }
            Page.Settings -> {
                drawCircle(color, d*.35f, style = line)
                drawCircle(color, d*.12f, style = line)
            }
        }
    }
}
