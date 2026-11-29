package com.bubble.intelligence

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import java.text.Normalizer
import java.util.Locale

internal enum class Maneuver(val symbol: String) {
    Straight("↑"), Left("↰"), Right("↱"), SlightLeft("↖"), SlightRight("↗"),
    SharpLeft("↶"), SharpRight("↷"), Roundabout("◯"), Arrive("◎")
}

internal data class Navigation(val provider: String, val maneuver: Maneuver? = null, val distance: String? = null)
internal data class Playback(val title: String, val artist: String, val playing: Boolean, val canToggle: Boolean)
internal data class TimerActivity(val deadline: Long)

internal object IslandData {
    val navigation = MutableStateFlow<Navigation?>(null)
    val playback = MutableStateFlow<Playback?>(null)
    val timer = MutableStateFlow<TimerActivity?>(null)
    val charging = MutableStateFlow<Int?>(null)
    var control: MediaController? = null

    fun togglePlayback() {
        val now = playback.value?.takeIf { it.canToggle } ?: return
        val transport = control?.transportControls ?: return
        if (now.playing) transport.pause() else transport.play()
    }
}

internal object NavigationText {
    private val providers = mapOf(
        "com.google.android.apps.maps" to "Google Maps",
        "com.waze" to "Waze",
        "cz.seznam.mapy" to "Mapy.com"
    )
    private val distance = Regex("""\b\d{1,4}(?:[.,]\d{1,3})?\s*(?:km|m|mi|ft|yd)\b""", RegexOption.IGNORE_CASE)
    private val normalization = Regex("\\p{M}+")
    private fun clean(value: String) = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(normalization, "")
    private val commands = listOf(
        Maneuver.Arrive to Regex("""\b(?:you (?:have )?arrived|arriv(?:e|al) at (?:your )?destination|cil je|dorazili jste|prijezd do cile)\b"""),
        Maneuver.Roundabout to Regex("""\b(?:at the roundabout|enter the roundabout|take the roundabout|na kruhovem objezdu|vjedte na kruhovy objezd)\b"""),
        Maneuver.SharpLeft to Regex("""\b(?:sharp left|ostre (?:odbocte )?(?:doleva|vlevo))\b"""),
        Maneuver.SharpRight to Regex("""\b(?:sharp right|ostre (?:odbocte )?(?:doprava|vpravo))\b"""),
        Maneuver.SlightLeft to Regex("""\b(?:slight left|keep left|mirne (?:odbocte )?(?:doleva|vlevo)|drzte se vlevo)\b"""),
        Maneuver.SlightRight to Regex("""\b(?:slight right|keep right|mirne (?:odbocte )?(?:doprava|vpravo)|drzte se vpravo)\b"""),
        Maneuver.Left to Regex("""\b(?:turn left|odbocte (?:doleva|vlevo))\b"""),
        Maneuver.Right to Regex("""\b(?:turn right|odbocte (?:doprava|vpravo))\b"""),
        Maneuver.Straight to Regex("""\b(?:continue straight|go straight|pokracujte rovne|jedte rovne)\b""")
    )

    fun parse(packageName: String, navigationCategory: Boolean, fields: List<String>): Navigation? {
        val provider = providers[packageName] ?: return null
        val instructions = fields.map { it.take(260) }.filter { it.isNotBlank() }
        for (source in instructions) {
            val normalized = clean(source)
            val matches = commands.flatMap { (direction, pattern) ->
                pattern.findAll(normalized).map { direction to it.range }.toList()
            }
            val distinct = matches.filter { (_, range) -> matches.none { (_, other) ->
                other != range && other.first <= range.first && other.last >= range.last
            } }
            if (distinct.size != 1) continue
            val maneuver = distinct.single().first
            if (maneuver == Maneuver.Arrive) return Navigation(provider, maneuver)
            // A bare neighbouring field is also used by providers for the next maneuver distance.
            // Only accept that format when the notification identifies itself as navigation.
            val sameField = distance.findAll(source).map { it.value }.toList()
            val separate = instructions.filter { distance.matches(it.trim()) }.map { it.trim() }
            val measurement = when {
                sameField.size == 1 -> sameField[0]
                sameField.isEmpty() && navigationCategory -> separate.distinct().singleOrNull()
                else -> null
            }
            if (measurement != null) return Navigation(provider, maneuver, measurement)
            if (navigationCategory) return Navigation(provider, maneuver)
        }
        return if (navigationCategory) Navigation(provider) else null
    }
}

class IslandNotifications : NotificationListenerService() {
    private lateinit var sessions: MediaSessionManager
    private var controller: MediaController? = null
    private var connected = false
    private val component by lazy { ComponentName(this, IslandNotifications::class.java) }
    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = refreshPlayback()
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            if (state?.state == PlaybackState.STATE_PLAYING) refreshPlayback() else refreshSessions()
        }

        override fun onSessionDestroyed() = refreshSessions()
    }
    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { refreshSessions() }
    private val prefs by lazy { getSharedPreferences("bubble", Context.MODE_PRIVATE) }
    private val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "islandNavigation") refreshNavigation()
        if (key == "islandMedia") refreshSessions()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        if (connected) return
        connected = true
        sessions = getSystemService(MediaSessionManager::class.java)
        prefs.registerOnSharedPreferenceChangeListener(listener)
        runCatching { sessions.addOnActiveSessionsChangedListener(sessionListener, component) }
        refreshSessions()
        refreshNavigation()
    }

    override fun onListenerDisconnected() {
        disconnect()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        if (!connected) return
        connected = false
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
        sessions.removeOnActiveSessionsChangedListener(sessionListener)
        observe(null)
        IslandData.navigation.value = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = refreshNavigation()
    override fun onNotificationRemoved(sbn: StatusBarNotification) = refreshNavigation()

    private fun refreshSessions() {
        if (!connected || !prefs.getBoolean("islandMedia", false)) {
            observe(null)
            return
        }
        val active = runCatching { sessions.getActiveSessions(component) }.getOrDefault(emptyList())
        observe(active.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: active.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED })
    }

    private fun observe(next: MediaController?) {
        if (controller?.sessionToken != next?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = next
            controller?.registerCallback(callback)
        }
        IslandData.control = controller
        refreshPlayback()
    }

    private fun refreshPlayback() {
        val current = controller
        val state = current?.playbackState
        val playing = state?.state == PlaybackState.STATE_PLAYING
        val title = current?.metadata?.description?.title?.toString()?.trim()?.take(90)
        IslandData.playback.value = if (state != null && !title.isNullOrEmpty() && connected &&
            prefs.getBoolean("islandMedia", false)) {
            val toggle = if (playing) PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY
            Playback(title, current.metadata?.description?.subtitle?.toString().orEmpty().take(90),
                playing, state.actions and (toggle or PlaybackState.ACTION_PLAY_PAUSE) != 0L)
        } else null
    }

    private fun refreshNavigation() {
        if (!connected || !prefs.getBoolean("islandNavigation", false)) {
            IslandData.navigation.value = null
            return
        }
        val notices = runCatching { activeNotifications.orEmpty() }.getOrDefault(emptyArray())
        val candidates = notices.asSequence().filter { it.isOngoing }.sortedByDescending { it.postTime }
            .mapNotNull { notice ->
                val notification = notice.notification
                NavigationText.parse(notice.packageName, android.os.Build.VERSION.SDK_INT >= 28 &&
                    notification.category == Notification.CATEGORY_NAVIGATION,
                    navigationFields(notification.extras))
            }.toList()
        IslandData.navigation.value = candidates.firstOrNull { it.maneuver != null } ?: candidates.firstOrNull()
    }

    private fun navigationFields(extras: Bundle): List<String> = listOf(
        Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT, Notification.EXTRA_SUB_TEXT
    ).mapNotNull { key -> runCatching { extras.getCharSequence(key)?.toString() }.getOrNull() }.distinct()
}
