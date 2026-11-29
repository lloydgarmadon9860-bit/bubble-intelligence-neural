package com.bubble.intelligence

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.math.roundToInt

internal data class IslandFrame(
    val navigation: Navigation?,
    val media: Playback?,
    val charging: Int?,
    val timer: Long?,
    val expanded: Boolean,
    val czech: Boolean,
    val style: String,
    val opacity: Int,
    val eco: Boolean
) {
    val active: Boolean get() = navigation != null || media != null || charging != null || timer != null
    val hasArrow: Boolean get() = navigation?.maneuver != null
    private val simultaneous: Int get() = listOf(navigation, media, charging, timer).count { it != null }
    val widthDp: Int get() = when {
        expanded -> 294
        hasArrow -> 74
        simultaneous > 1 -> 208
        active -> 164
        else -> 68
    }
    val heightDp: Int get() = when {
        expanded && hasArrow -> 194
        expanded -> 132
        hasArrow -> 74
        else -> 34
    }
}

@Suppress("ViewConstructor") // Created programmatically by IslandService.
internal class IslandWindow(
    context: Context,
    private val expand: () -> Unit,
    private val open: () -> Unit,
    private val stop: () -> Unit
) : FrameLayout(context) {
    private var previous: IslandFrame? = null
    private var timerText: TextView? = null
    private var mountedOrb: GlassOrb? = null
    private val pearl = 0xfff5f7ff.toInt()
    private val muted = 0xffc0c7df.toInt()
    private val visibleBody = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
    }

    init {
        clipChildren = false
        clipToPadding = false
        isFocusable = false
        addView(visibleBody, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
        setOnClickListener {
            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            expand()
        }
        setOnLongClickListener {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            stop()
            true
        }
    }

    fun bind(frame: IslandFrame) {
        val old = previous
        if (old == frame) return
        previous = frame
        if (old != null && mountedOrb != null && old.hasArrow && frame.hasArrow && !frame.expanded &&
            old.copy(navigation = frame.navigation, timer = frame.timer, media = frame.media,
                charging = frame.charging) == frame) {
            mountedOrb?.navigation = frame.navigation
            contentDescription = summary(frame)
            return
        }
        if (old != null && old.timer != null && frame.timer != null && old.copy(timer = frame.timer) == frame) {
            timerText?.text = timerLabel(frame)
            contentDescription = summary(frame)
            return
        }
        val changedMode = old != null && (old.widthDp != frame.widthDp || old.heightDp != frame.heightDp)
        timerText = null
        mountedOrb = null
        visibleBody.removeAllViews()
        visibleBody.background = if (frame.hasArrow && !frame.expanded) null else background(frame)
        visibleBody.setPadding(dp(6), dp(if (frame.expanded) 4 else 0), dp(6), dp(if (frame.expanded) 4 else 0))
        contentDescription = summary(frame)
        if (frame.expanded) renderExpanded(frame)
        else if (frame.hasArrow) {
            visibleBody.setPadding(0, 0, 0, 0)
            visibleBody.addView(orb(frame), LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        } else renderCompact(frame)
        if (changedMode) {
            visibleBody.animate().cancel()
            visibleBody.alpha = .70f
            visibleBody.animate().alpha(1f).setDuration(160).start()
        }
    }

    private fun renderCompact(frame: IslandFrame) {
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.HORIZONTAL
        }
        visibleBody.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        val features = activityLabels(frame)
        if (features.isEmpty()) {
            row.addView(label("●", 10f, 0xffa48bff.toInt()), LinearLayout.LayoutParams(dp(17), LayoutParams.WRAP_CONTENT))
            row.addView(label("Bubble", 11f, pearl))
            return
        }
        features.take(2).forEach { (text, isTimer) ->
            val item = label(text, 11f, pearl)
            if (isTimer) timerText = item
            row.addView(item, LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun renderExpanded(frame: IslandFrame) {
        frame.navigation?.let {
            if (frame.hasArrow) visibleBody.addView(orb(frame), LinearLayout.LayoutParams(dp(84), dp(84)))
            visibleBody.addView(label(it.provider, 12f, pearl))
            if (it.maneuver == null || it.distance == null && it.maneuver != Maneuver.Arrive) {
                visibleBody.addView(label(
                    if (it.maneuver == null) choose(frame, "Směr není dostupný", "Direction unavailable")
                    else choose(frame, "Vzdálenost není dostupná", "Distance unavailable"), 11f, muted
                ))
            }
        }
        frame.media?.let { media ->
            val row = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
            val title = if (media.artist.isBlank()) media.title else "${media.title} · ${media.artist}"
            row.addView(label(title, 12f, pearl), LinearLayout.LayoutParams(0, dp(28), 1f))
            if (media.canToggle) {
                row.addView(action(if (media.playing) "Ⅱ" else "▶",
                    if (media.playing) choose(frame, "Pozastavit hudbu", "Pause music")
                    else choose(frame, "Přehrát hudbu", "Play music"), IslandData::togglePlayback), rowButton())
            }
            visibleBody.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        if (frame.charging != null || frame.timer != null) {
            val row = LinearLayout(context).apply { gravity = Gravity.CENTER }
            frame.charging?.let { row.addView(label(chargeLabel(frame, it), 11f, muted), equalColumn()) }
            frame.timer?.let {
                timerText = label(timerLabel(frame), 11f, pearl)
                row.addView(timerText, equalColumn())
            }
            visibleBody.addView(row, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(19)))
        }
        if (!frame.active) visibleBody.addView(label(choose(frame, "Žádná živá aktivita", "No live activity"), 12f, muted))
        val controls = LinearLayout(context).apply { gravity = Gravity.CENTER }
        val go = choose(frame, "Otevřít Bubble", "Open Bubble")
        val collapse = choose(frame, "Sbalit", "Collapse")
        controls.addView(action(go, go, open), equalColumn())
        controls.addView(action(collapse, collapse, expand), equalColumn())
        visibleBody.addView(controls, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(40)))
    }

    private fun orb(frame: IslandFrame) = GlassOrb(context).apply {
        frameLimit = if (frame.eco) 30 else 60
        navigation = frame.navigation
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }.also { mountedOrb = it }

    private fun background(frame: IslandFrame): GradientDrawable {
        val tint = frame.opacity * 255 / 100
        val colors = when (frame.style) {
            "Black" -> intArrayOf(Color.argb(tint, 5, 6, 9), Color.argb(tint, 5, 6, 9))
            "Spectral" -> intArrayOf(Color.argb(tint, 38, 27, 77), Color.argb(tint, 13, 32, 61))
            else -> intArrayOf(Color.argb(tint, 27, 31, 49), Color.argb(tint, 9, 13, 25))
        }
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            cornerRadius = dp(if (frame.expanded) 24 else 20).toFloat()
            setStroke(dp(1), if (frame.style == "Black") 0x55393742 else 0x797988b2)
        }
    }

    private fun summary(frame: IslandFrame): String {
        val navigation = frame.navigation?.maneuver?.symbol?.let { "$it ${frame.navigation.distance.orEmpty()}" }
        val facts = listOfNotNull(navigation) + activityLabels(frame).map { it.first }
        return ("Bubble Island" + if (facts.isEmpty()) "" else facts.joinToString(prefix = " · ", separator = " · "))
    }

    private fun activityLabels(frame: IslandFrame): List<Pair<String, Boolean>> = buildList {
        frame.navigation?.let { add((it.provider + if (it.maneuver == null) " · —" else "") to false) }
        frame.media?.let { add(((if (it.playing) "♪ " else "Ⅱ ") + it.title) to false) }
        if (frame.timer != null) add(timerLabel(frame) to true)
        frame.charging?.let { add(chargeLabel(frame, it) to false) }
    }

    private fun timerLabel(frame: IslandFrame): String {
        val seconds = frame.timer ?: return ""
        val time = if (seconds == 0L) choose(frame, "Hotovo", "Finished") else
            String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)
        return "◷ $time"
    }

    private fun chargeLabel(frame: IslandFrame, percent: Int): String =
        choose(frame, "Nabíjení", "Charging") + " $percent %"

    private fun action(text: String, description: String, callback: () -> Unit) =
        label(text, 12f, 0xffc1b5ff.toInt()).apply {
            contentDescription = description
            setOnClickListener { callback() }
        }

    private fun label(value: String, size: Float, tint: Int) = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(tint)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER
        isSingleLine = true
        ellipsize = TextUtils.TruncateAt.END
        includeFontPadding = false
        setPadding(dp(4), 0, dp(4), 0)
    }

    private fun equalColumn() = LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
    private fun rowButton() = LinearLayout.LayoutParams(dp(45), dp(40))
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private fun choose(frame: IslandFrame, cz: String, en: String) = if (frame.czech) cz else en
}
