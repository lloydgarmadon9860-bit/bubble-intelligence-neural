package com.bubble.intelligence

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.net.Uri
import android.os.Process
import android.provider.Settings
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

@Composable internal fun DeviceTools(state: BubbleState, back: () -> Unit) {
    val context = LocalContext.current
    val launcher = remember { context.getSystemService(LauncherApps::class.java) }
    val user = remember { Process.myUserHandle() }
    val known = remember { runCatching { launcher.getActivityList(null, user).sortedBy { it.label.toString().lowercase() } }
        .getOrDefault(emptyList()) }
    val shortcutManager = remember { context.getSystemService(ShortcutManager::class.java) }
    var query by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    fun runAction(action: () -> Unit) {
        message = try {
            action()
            ""
        } catch (_: ActivityNotFoundException) {
            state.tr("Akce není v zařízení dostupná.", "This action is unavailable on the device.")
        } catch (_: SecurityException) {
            state.tr("Android tuto akci nepovolil.", "Android denied this action.")
        } catch (_: IllegalStateException) {
            state.tr("Tuto akci teď nelze spustit.", "This action could not start right now.")
        }
    }
    ScrollPage {
        TextButton(onClick = back) { Text(state.tr("Zpět", "Back")) }
        Headline(state.tr("Akce zařízení", "Device actions"), state.tr("Otevírání aplikací a systémových nastavení", "Open apps and Android settings"))
        CardPanel {
            listOf(
                state.tr("Wi-Fi", "Wi-Fi") to Settings.ACTION_WIFI_SETTINGS,
                "Bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS,
                state.tr("Baterie", "Battery") to Intent.ACTION_POWER_USAGE_SUMMARY,
                state.tr("Oprávnění Bubble", "Bubble permissions") to Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            ).forEach { (label, action) ->
                OutlinedButton(onClick = {
                    runAction {
                        context.startActivity(Intent(action).apply {
                            if (action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                        })
                    }
                }) { Text(label) }
            }
            if (shortcutManager.isRequestPinShortcutSupported) {
                OutlinedButton(onClick = {
                    runAction {
                        check(shortcutManager.requestPinShortcut(ShortcutInfo.Builder(context, "bubble-actions")
                            .setShortLabel(state.tr("Akce Bubble", "Bubble actions"))
                            .setIntent(Intent(Intent.ACTION_VIEW).setClass(context, MainActivity::class.java)
                                .putExtra(MainActivity.OPEN_ACTIONS, true))
                            .build(), null))
                    }
                }) { Text(state.tr("Připnout zkratku Akce Bubble", "Pin Bubble actions shortcut")) }
            }
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(state.tr("Hledat aplikaci", "Find an app")) })
        if (query.isNotBlank()) {
            val matches = known.filter { it.label.toString().contains(query.trim(), ignoreCase = true) }
            if (matches.isEmpty()) Text(state.tr("Žádná aplikace neodpovídá.", "No matching app."))
            matches.take(25).forEach { app ->
                TextButton(onClick = { runAction { launcher.startMainActivity(app.componentName, user, null, null) } }) {
                    Text(app.label.toString())
                }
            }
        }
        if (message.isNotEmpty()) Text(message)
    }
}
