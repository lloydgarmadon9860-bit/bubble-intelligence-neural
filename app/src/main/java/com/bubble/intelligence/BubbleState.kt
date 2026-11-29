package com.bubble.intelligence

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

internal data class LocalTurn(val prompt: String, val result: String)

internal class BubbleState(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("bubble", 0)
    private val vault = MemoryVault(app)
    var vaultEnabled by mutableStateOf(prefs.getBoolean("vaultEnabled", false))
        private set
    var memoryNotes by mutableStateOf(emptyList<MemoryNote>())
        private set
    var vaultBusy by mutableStateOf(false)
        private set
    var vaultError by mutableStateOf(false)
        private set

    init {
        if (vaultEnabled) vaultOperation { }
    }

    fun toggleVault(enabled: Boolean) {
        if (vaultBusy) return
        vaultEnabled = enabled
        prefs.edit().putBoolean("vaultEnabled", enabled).apply()
        memoryNotes = emptyList()
        vaultError = false
        if (enabled) vaultOperation { }
    }

    fun saveMemory(id: Long?, text: String, done: () -> Unit) {
        if (!vaultEnabled || text.isBlank()) return
        vaultOperation(done) { vault.save(id, text.trim().take(4000)) }
    }

    suspend fun saveActionNote(text: String): Boolean {
        if (!vaultEnabled || vaultBusy || text.isBlank()) return false
        vaultBusy = true
        vaultError = false
        return try {
            memoryNotes = withContext(Dispatchers.IO) {
                vault.save(null, text)
                vault.list()
            }
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            vaultError = true
            false
        } finally {
            vaultBusy = false
        }
    }

    fun deleteMemory(id: Long?) = vaultOperation { vault.delete(id) }

    fun removeDuplicates(ids: List<Long>) = vaultOperation { vault.deleteDuplicates(ids) }

    private fun vaultOperation(done: () -> Unit = {}, action: () -> Unit) {
        if (vaultBusy) return
        vaultBusy = true
        vaultError = false
        viewModelScope.launch {
            try {
                val enabled = vaultEnabled
                memoryNotes = withContext(Dispatchers.IO) {
                    action()
                    if (enabled) vault.list() else emptyList()
                }
                done()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                vaultError = true
            } finally {
                vaultBusy = false
            }
        }
    }

    var voiceProfile by mutableStateOf(VoiceProfile.entries.firstOrNull {
        it.name == prefs.getString("voiceProfile", "Luna")
    } ?: VoiceProfile.Luna)
        private set
    var visualMode by mutableStateOf(VisualMode.Idle)
    var speechLevel by mutableStateOf(0f)
    var quality by mutableStateOf(GraphicsQuality.entries.find { it.name == prefs.getString("quality", null) }
        ?: GraphicsQuality.Balanced)
        private set
    var edgeStyle by mutableStateOf(EdgeStyle.entries.find { it.name == prefs.getString("edge_style", null) }
        ?: EdgeStyle.Fluid)
        private set
    var reducedMotion by mutableStateOf(prefs.getBoolean("reduced_motion", false))
        private set
    var neon by mutableStateOf(prefs.getInt("neon", 85))
        private set
    var glassOpacity by mutableStateOf(prefs.getInt("glass_opacity", 65))
        private set

    fun chooseQuality(value: GraphicsQuality) {
        quality = value
        prefs.edit().putString("quality", value.name).apply()
    }

    fun chooseEdgeStyle(value: EdgeStyle) {
        edgeStyle = value
        prefs.edit().putString("edge_style", value.name).apply()
    }

    fun setMotion(value: Boolean) {
        reducedMotion = value
        prefs.edit().putBoolean("reduced_motion", value).apply()
    }

    fun adjustNeon(value: Int) {
        neon = value
        prefs.edit().putInt("neon", value).apply()
    }

    fun adjustGlassOpacity(value: Int) {
        glassOpacity = value
        prefs.edit().putInt("glass_opacity", value).apply()
    }

    var voiceSpeed by mutableStateOf(prefs.getInt("voiceSpeed", 100))
        private set

    fun chooseVoiceProfile(value: VoiceProfile) {
        voiceProfile = value
        prefs.edit().putString("voiceProfile", value.name).apply()
    }

    fun changeVoiceSpeed(value: Int) {
        voiceSpeed = value
        prefs.edit().putInt("voiceSpeed", value).apply()
    }

    var czech by mutableStateOf(prefs.getBoolean("cz", true))
        private set
    var onboarded by mutableStateOf(prefs.getBoolean("onboarded", false))
        private set
    var eco by mutableStateOf(prefs.getBoolean("eco", false))
        private set
    var light by mutableStateOf(prefs.getBoolean("light", false))
        private set
    var islandOptions by mutableStateOf(IslandOptions.from(prefs))
        private set
    var turns by mutableStateOf(emptyList<LocalTurn>())
        private set
    var draft by mutableStateOf("")
    var proactiveTimers by mutableStateOf(prefs.getBoolean("proactive_timers", false))
        private set
    fun toggleTimerNotifications(enabled: Boolean) {
        proactiveTimers = enabled
        prefs.edit().putBoolean("proactive_timers", enabled).apply()
        if (!enabled) TimerNotification.clear(getApplication())
    }

    var timerSeconds by mutableStateOf<Int?>(null)
        private set
    private var timerJob: Job? = null

    internal fun startTimer(minutes: Int) {
        timerJob?.cancel()
        TimerNotification.clear(getApplication())
        val end = SystemClock.elapsedRealtime() + minutes * 60_000L
        timerSeconds = minutes * 60
        IslandData.timer.value = TimerActivity(end)
        timerJob = viewModelScope.launch {
            while (true) {
                val millis = end - SystemClock.elapsedRealtime()
                timerSeconds = ((millis + 999) / 1000).coerceAtLeast(0).toInt()
                if (millis <= 0) {
                    if (proactiveTimers) TimerNotification.post(getApplication(), czech)
                    break
                }
                delay((millis % 1000).takeIf { it > 0 } ?: 1000)
            }
        }
    }

    fun tr(cs: String, en: String) = if (czech) cs else en
    fun language(value: Boolean) { czech = value; prefs.edit().putBoolean("cz", value).apply() }
    fun onboarding(done: Boolean) { onboarded = done; prefs.edit().putBoolean("onboarded", done).apply() }
    fun power(value: Boolean) { eco = value; prefs.edit().putBoolean("eco", value).apply() }
    fun theme(value: Boolean) { light = value; prefs.edit().putBoolean("light", value).apply() }
    fun islandOption(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
        islandOptions = IslandOptions.from(prefs)
    }
    fun islandOption(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
        islandOptions = IslandOptions.from(prefs)
    }
    fun islandStyle(value: String) {
        prefs.edit().putString("islandStyle", value).apply()
        islandOptions = IslandOptions.from(prefs)
    }

    fun clear() {
        turns = emptyList()
        draft = ""
    }

    fun cancelTimer() {
        timerJob?.cancel()
        TimerNotification.clear(getApplication())
        timerJob = null
        timerSeconds = null
        IslandData.timer.value = null
    }

    fun send(input: String = draft): String? {
        val prompt = input.trim()
        if (prompt.isEmpty()) return null
        val command = spokenCommand(prompt).lowercase(Locale.ROOT)
        val locale = if (czech) Locale.forLanguageTag("cs-CZ") else Locale.US
        val answer = when {
            command in setOf("/time", "/čas") -> LocalDateTime.now()
                .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
            command in setOf("/date", "/datum") -> LocalDateTime.now()
                .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale))
            command in setOf("/help", "/pomoc") -> tr(
                "/čas · aktuální čas\n/datum · dnešní datum\n/calc 18*7 · výpočet\n/timer 5 · pětiminutový časovač v aplikaci",
                "/time · current time\n/date · today's date\n/calc 18*7 · calculation\n/timer 5 · five-minute in-app timer"
            )
            command.startsWith("/calc ") -> calculate(command.removePrefix("/calc ")) ?: tr(
                "Použij dvě čísla a jedno znaménko +, −, × nebo ÷. Dělitel musí být nenulový.",
                "Enter two numbers with one operator +, −, × or ÷. The divisor must be nonzero."
            )
            command.startsWith("/timer ") -> {
                val minutes = command.removePrefix("/timer ").trim().toIntOrNull()
                if (minutes == null || minutes !in 1..180) {
                    tr("Zadej celé číslo od 1 do 180 minut.", "Enter a whole number from 1 to 180 minutes.")
                } else {
                    startTimer(minutes)
                    tr("Časovač běží · $minutes min", "Timer started · $minutes min")
                }
            }
            else -> tr("Místní příkazy zobrazíš zadáním /pomoc.", "Type /help to see the local commands.")
        }
        turns = (turns + LocalTurn(prompt, answer)).takeLast(20)
        draft = ""
        return answer
    }

    companion object {
        private val expression = Regex("""^\s*(-?\d{1,32}(?:[.,]\d{1,16})?)\s*([+\-−*×/÷])\s*(-?\d{1,32}(?:[.,]\d{1,16})?)\s*$""")

        internal fun calculate(input: String): String? {
            val (a, operator, b) = expression.matchEntire(input)?.destructured ?: return null
            val left = BigDecimal(a.replace(',', '.'))
            val right = BigDecimal(b.replace(',', '.'))
            val result = when (operator) {
                "+" -> left + right
                "-", "−" -> left - right
                "*", "×" -> left * right
                else -> if (right.signum() == 0) return null else left.divide(right, MathContext.DECIMAL128)
            }
            return result.stripTrailingZeros().toPlainString()
        }
    }
}


internal data class IslandOptions(
    val media: Boolean, val navigation: Boolean, val battery: Boolean, val timer: Boolean,
    val hideIdle: Boolean, val size: Int, val offset: Int, val opacity: Int, val style: String
) {
    companion object {
        fun from(prefs: android.content.SharedPreferences) = IslandOptions(
            prefs.getBoolean("islandMedia", false), prefs.getBoolean("islandNavigation", false),
            prefs.getBoolean("islandCharge", true), prefs.getBoolean("islandTimer", true),
            prefs.getBoolean("islandHideIdle", false), prefs.getInt("islandSize", 100),
            prefs.getInt("islandOffset", 0), prefs.getInt("islandOpacity", 90),
            prefs.getString("islandStyle", "Glass") ?: "Glass"
        )
    }
}
