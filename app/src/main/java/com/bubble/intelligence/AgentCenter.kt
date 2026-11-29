package com.bubble.intelligence

import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Process
import android.provider.CalendarContract
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface ActionStep {
    data class Timer(val minutes: Int) : ActionStep
    data class Note(val text: String) : ActionStep
    data class Open(val name: String) : ActionStep
    data class Calendar(val title: String) : ActionStep
}

internal fun parseActionPlan(input: String): List<ActionStep>? {
    val rows = input.lineSequence().map(String::trim).filter(String::isNotBlank).toList()
    if (rows.isEmpty() || rows.size > 12) return null
    val steps = rows.map { row ->
        val value = row.substringAfter(' ', "").trim()
        if (value.isEmpty() || value.length > 500) return null
        when (row.substringBefore(' ').lowercase(java.util.Locale.ROOT)) {
            "timer", "časovač" -> ActionStep.Timer(value.toIntOrNull()?.takeIf { it in 1..180 } ?: return null)
            "note", "poznámka" -> ActionStep.Note(value)
            "open", "otevři" -> ActionStep.Open(value)
            "calendar", "kalendář" -> ActionStep.Calendar(value)
            else -> return null
        }
    }
    if (steps.dropLast(1).any { it is ActionStep.Open || it is ActionStep.Calendar }) return null
    return steps
}

@Composable internal fun AgentCenter(state: BubbleState, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by rememberSaveable { mutableStateOf("") }
    var confirmation by remember { mutableStateOf<List<ActionStep>?>(null) }
    var history by remember { mutableStateOf(emptyList<String>()) }
    var message by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(emptyList<MemoryNote>()) }
    var job by remember { mutableStateOf<Job?>(null) }
    var saving by remember { mutableStateOf(false) }
    val vault = remember { MemoryVault(context, "bubble-routines.db", "bubble.routines.v1") }
    DisposableEffect(vault) {
        onDispose {
            job?.cancel()
            state.visualMode = VisualMode.Idle
        }
    }
    BackHandler(onBack = back)

    suspend fun persist(command: () -> Unit) {
        saving = true
        try {
            saved = withContext(Dispatchers.IO) { command(); vault.list() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            message = state.tr("Přístup k šifrovaným rutinám selhal.", "Could not access encrypted routines.")
        } finally {
            saving = false
        }
    }
    LaunchedEffect(vault) { persist { } }

    fun label(step: ActionStep): String = when (step) {
        is ActionStep.Timer -> state.tr("Časovač", "Timer") + " · ${step.minutes} min"
        is ActionStep.Note -> state.tr("Poznámka", "Note") + " · ${step.text}"
        is ActionStep.Open -> state.tr("Otevřít", "Open") + " · ${step.name}"
        is ActionStep.Calendar -> state.tr("Návrh události", "Event draft") + " · ${step.title}"
    }
    fun runPlan(plan: List<ActionStep>) {
        history = emptyList()
        message = ""
        job = scope.launch {
            state.visualMode = VisualMode.Agent
            try {
                for (step in plan) {
                    delay(250)
                    val done = try {
                        when (step) {
                            is ActionStep.Timer -> { state.startTimer(step.minutes); true }
                            is ActionStep.Note -> state.saveActionNote(step.text)
                            is ActionStep.Open -> {
                                val apps = context.getSystemService(LauncherApps::class.java)
                                val user = Process.myUserHandle()
                                val app = apps.getActivityList(null, user)
                                    .singleOrNull { it.label.toString().equals(step.name, ignoreCase = true) }
                                if (app == null) false else {
                                    apps.startMainActivity(app.componentName, user, null, null)
                                    true
                                }
                            }
                            is ActionStep.Calendar -> {
                                context.startActivity(Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                                    .putExtra(CalendarContract.Events.TITLE, step.title))
                                true
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: RuntimeException) {
                        false
                    }
                    history = history + ((if (done) "✓ " else "× ") + label(step))
                    if (!done) {
                        message = state.tr("Krok selhal. U poznámek zapni paměť, u aplikací použij přesný název.",
                            "Step failed. Enable the memory vault for notes and use the exact app name.")
                        break
                    }
                }
                state.visualMode = if (message.isEmpty()) VisualMode.Success else VisualMode.Error
                delay(700)
            } finally {
                state.visualMode = VisualMode.Idle
                job = null
            }
        }
    }

    ScrollPage {
        TextButton(onClick = back) { Text(state.tr("Zpět", "Back")) }
        Headline("Agent Center", state.tr("Místní plánovač akcí a uložených rutin.", "Local planner for actions and saved routines."))
        Text(state.tr(
            "Jeden krok na řádek. Příkazy: časovač 5, poznámka text, otevři Název, kalendář Název. Otevření aplikace nebo návrh události patří na konec.",
            "One step per line. Commands: timer 5, note text, open App, calendar Title. Opening an app or a calendar draft must be the final step."))
        OutlinedTextField(draft, { draft = it.take(4000); message = "" }, Modifier.fillMaxWidth(),
            label = { Text(state.tr("Kroky rutiny", "Routine steps")) }, minLines = 3, maxLines = 8)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = job == null && draft.isNotBlank(), onClick = {
                confirmation = parseActionPlan(draft)
                if (confirmation == null) message = state.tr("Zkontroluj formát kroků.", "Check the step format.")
            }) { Text(state.tr("Zkontrolovat plán", "Review plan")) }
            if (job != null) OutlinedButton(onClick = {
                job?.cancel()
                message = state.tr("Další kroky zastaveny.", "Remaining steps stopped.")
            }) { Text(state.tr("Zastavit", "Stop")) }
        }
        OutlinedButton(enabled = !saving && job == null && draft.isNotBlank(), onClick = {
            val value = draft.trim()
            when {
                parseActionPlan(value) == null -> message = state.tr("Zkontroluj formát kroků.", "Check the step format.")
                saved.any { it.text == value } -> message = state.tr("Rutina už je uložená.", "Routine is already saved.")
                else -> scope.launch { persist { vault.save(null, value) } }
            }
        }) { Text(state.tr("Uložit rutinu", "Save routine")) }
        if (saved.isNotEmpty()) CardPanel {
            Text(state.tr("Uložené rutiny", "Saved routines"))
            saved.forEach { entry ->
                Text(entry.text.lineSequence().first())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(enabled = job == null, onClick = { draft = entry.text }) {
                        Text(state.tr("Načíst", "Load"))
                    }
                    TextButton(enabled = !saving, onClick = { scope.launch { persist { vault.delete(entry.id) } } }) {
                        Text(state.tr("Smazat", "Delete"))
                    }
                }
            }
        }
        if (message.isNotBlank()) Text(message)
        if (history.isNotEmpty()) CardPanel {
            Text(state.tr("Průběh úkolu", "Task progress"))
            history.forEach { Text(it) }
        }
    }
    confirmation?.let { plan ->
        AlertDialog(onDismissRequest = { confirmation = null },
            title = { Text(state.tr("Spustit tento plán?", "Run this plan?")) },
            text = { Text(plan.joinToString("\n", transform = ::label)) },
            dismissButton = { TextButton(onClick = { confirmation = null }) { Text(state.tr("Zrušit", "Cancel")) } },
            confirmButton = { TextButton(onClick = { confirmation = null; runPlan(plan) }) { Text(state.tr("Spustit", "Run")) } })
    }
}
