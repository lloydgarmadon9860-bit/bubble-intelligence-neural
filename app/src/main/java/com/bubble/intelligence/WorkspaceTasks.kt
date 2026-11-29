package com.bubble.intelligence

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private data class WorkItem(val id: String, val title: String, val done: Boolean = false)

@Composable internal fun WorkspaceTasks(state: BubbleState) {
    var documents by rememberSaveable { mutableStateOf(false) }
    if (documents) {
        DocumentReader(state) { documents = false }
        return
    }
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("bubble-work", Context.MODE_PRIVATE) }
    var items by remember {
        mutableStateOf(runCatching {
            val data = JSONArray(preferences.getString("tasks", "[]"))
            List(data.length()) { index ->
                data.getJSONObject(index).let { WorkItem(it.getString("id"), it.getString("title"), it.getBoolean("done")) }
            }
        }.getOrDefault(emptyList()))
    }
    var query by rememberSaveable { mutableStateOf("") }
    var draft by rememberSaveable { mutableStateOf("") }
    fun persist(next: List<WorkItem>) {
        val data = JSONArray()
        next.forEach { data.put(JSONObject().put("id", it.id).put("title", it.title).put("done", it.done)) }
        preferences.edit().putString("tasks", data.toString()).apply()
        items = next
    }
    ScrollPage {
        Headline("Bubble Workspace", state.tr("Místní úkoly, dokumenty a text.", "Local tasks, documents, and text."))
        OutlinedButton(onClick = { documents = true }) { Text(state.tr("Čtečka dokumentů", "Document reader")) }
        CardPanel {
            OutlinedTextField(draft, { draft = it.take(200) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(state.tr("Nový úkol", "New task")) })
            OutlinedButton(onClick = {
                persist(items + WorkItem(UUID.randomUUID().toString(), draft.trim()))
                draft = ""
            }, enabled = draft.isNotBlank() && items.size < 150) { Text(state.tr("Přidat", "Add")) }
            Text(state.tr("Dokončeno", "Completed") + " · ${items.count { it.done }} / ${items.size}")
        }
        if (items.isNotEmpty()) OutlinedTextField(query, { query = it.take(180) }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(state.tr("Hledat úkoly", "Search tasks")) })
        items.filter { it.title.contains(query.trim(), ignoreCase = true) }.sortedBy { it.done }.forEach { item ->
            CardPanel {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Checkbox(item.done, { checked ->
                        persist(items.map { if (it.id == item.id) it.copy(done = checked) else it })
                    })
                    Text(item.title, modifier = Modifier.weight(1f))
                    TextButton(onClick = { persist(items.filterNot { it.id == item.id }) }) {
                        Text(state.tr("Smazat", "Delete"))
                    }
                }
            }
        }
    }
}
