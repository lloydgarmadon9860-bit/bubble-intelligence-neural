package com.bubble.intelligence

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class IslandService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs get() = getSharedPreferences("bubble", MODE_PRIVATE)
    private lateinit var windows: WindowManager
    private lateinit var displayManager: DisplayManager
    private var window: IslandWindow? = null
    private var params: WindowManager.LayoutParams? = null
    private var current = IslandSnapshot()
    private var expanded = false
    private var expandUntil = 0L
    private var tickerStarted = false
    private var foreground = false
    private var observing = false
    private var failureDuringRender = false
    private val changes = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key?.startsWith("island") == true || key == "cz" || key == "eco") render()
    }
    private val displayChanges = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) = render()
    }
    private val system = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_BATTERY_CHANGED) {
                val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 0)
                IslandData.charging.value = if (plugged && scale > 0 && level in 0..scale) {
                    (100f * level / scale).roundToInt()
                } else null
            }
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                expanded = false
                detach()
            } else {
                render()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!foreground) {
            startForeground(4, notification())
            foreground = true
            startMonitoring()
        }
        render()
        return START_NOT_STICKY
    }

    private fun startMonitoring() {
        windows = getSystemService(WindowManager::class.java)
        displayManager = getSystemService(DisplayManager::class.java)
        prefs.registerOnSharedPreferenceChangeListener(changes)
        displayManager.registerDisplayListener(displayChanges, Handler(Looper.getMainLooper()))
        observing = true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(system, filter, RECEIVER_NOT_EXPORTED)
        else registerReceiver(system, filter)
        scope.launch {
            combine(IslandData.navigation, IslandData.playback, IslandData.charging, IslandData.timer,
                ::IslandSnapshot).collect { snapshot ->
                current = snapshot
                render()
                if (snapshot.timer != null || expanded) tick()
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        render()
    }

    private fun tick() {
        if (tickerStarted) return
        tickerStarted = true
        scope.launch {
            while (current.timer != null || expanded) {
                delay(500)
                val now = SystemClock.elapsedRealtime()
                if (expanded && now >= expandUntil) expanded = false
                val timer = current.timer
                if (timer != null && now >= timer.deadline + 15_000L) {
                    IslandData.timer.compareAndSet(timer, null)
                }
                render()
            }
            tickerStarted = false
        }
    }

    private fun expandOrCollapse() {
        expanded = !expanded
        if (expanded) {
            expandUntil = SystemClock.elapsedRealtime() + 9_000L
            tick()
        }
        render()
    }

    private fun render() {
        if (!foreground || !observing || failureDuringRender) return
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val interactive = getSystemService(PowerManager::class.java).isInteractive
        if (locked || !interactive || resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            detach()
            running.value = true
            return
        }
        val navigation = current.navigation.takeIf { prefs.getBoolean("islandNavigation", false) }
        val media = current.playback.takeIf { prefs.getBoolean("islandMedia", false) }
        val charge = current.charging.takeIf { prefs.getBoolean("islandCharge", true) }
        val timerSeconds = current.timer?.let { (((it.deadline - SystemClock.elapsedRealtime()) + 999) / 1000).coerceAtLeast(0) }
            .takeIf { prefs.getBoolean("islandTimer", true) }
        val frame = IslandFrame(navigation, media, charge, timerSeconds, expanded,
            prefs.getBoolean("cz", true), prefs.getString("islandStyle", "Glass") ?: "Glass",
            prefs.getInt("islandOpacity", 90).coerceIn(50, 100),
            prefs.getBoolean("eco", false))
        if (!frame.active && !expanded && prefs.getBoolean("islandHideIdle", false)) {
            detach()
            running.value = true
            return
        }
        val view = window ?: IslandWindow(this, ::expandOrCollapse, ::openApp, { stopSelf() })
        val placement = place(frame)
        try {
            if (window == null) {
                view.bind(frame)
                windows.addView(view, placement)
                window = view
                params = placement
            } else {
                val old = params
                if (old == null || old.width != placement.width || old.height != placement.height ||
                    old.x != placement.x || old.y != placement.y) {
                    windows.updateViewLayout(view, placement)
                    params = placement
                }
                view.bind(frame)
            }
            running.value = true
        } catch (_: WindowManager.BadTokenException) {
            failureDuringRender = true
            stopSelf()
        } catch (_: SecurityException) {
            failureDuringRender = true
            stopSelf()
        }
    }

    private fun place(frame: IslandFrame): WindowManager.LayoutParams {
        val density = resources.displayMetrics.density
        val scale = prefs.getInt("islandSize", 100).coerceIn(85, 115) / 100f
        val metrics = if (Build.VERSION.SDK_INT >= 30) windows.currentWindowMetrics else null
        val screen = if (Build.VERSION.SDK_INT >= 30 && metrics != null) metrics.bounds.width()
            else resources.displayMetrics.widthPixels
        val maxWidth = (screen - (16 * density).roundToInt()).coerceAtLeast(1)
        val width = (frame.widthDp * density * scale).roundToInt().coerceIn(1, maxWidth)
        val height = (frame.heightDp * density * scale).roundToInt()
        val status = if (Build.VERSION.SDK_INT >= 30 && metrics != null) {
            val insets = metrics.windowInsets
            val systemTop = insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top
            systemTop to insets.displayCutout?.boundingRectTop?.takeUnless { it.isEmpty }?.centerX()
        } else {
            @Suppress("DiscouragedApi") val resource = resources.getIdentifier("status_bar_height", "dimen", "android")
            val top = if (resource > 0) resources.getDimensionPixelSize(resource) else (24 * density).roundToInt()
            top to null
        }
        val center = status.second ?: screen / 2
        val horizontal = prefs.getInt("islandOffset", 0).coerceIn(-80, 80)
        val x = (center - width / 2 + (horizontal * density).roundToInt()).coerceIn(0, (screen - width).coerceAtLeast(0))
        return WindowManager.LayoutParams(
            width, height, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            @Suppress("RtlHardcoded")
            gravity = Gravity.TOP or Gravity.LEFT
            this.x = x
            y = status.first + (2 * density).roundToInt()
            title = "Bubble Island"
            if (Build.VERSION.SDK_INT >= 30) {
                // We account for the status bar and cutout once in the position above.
                setFitInsetsTypes(0)
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= 28) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun detach() {
        window?.let { view ->
            if (view.isAttachedToWindow) runCatching { windows.removeViewImmediate(view) }
        }
        window = null
        params = null
    }

    override fun onDestroy() {
        foreground = false
        scope.cancel()
        if (observing) {
            unregisterReceiver(system)
            displayManager.unregisterDisplayListener(displayChanges)
            prefs.unregisterOnSharedPreferenceChangeListener(changes)
        }
        detach()
        IslandData.charging.value = null
        running.value = false
        super.onDestroy()
    }

    private fun appIntent() = Intent(this, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    private fun openApp() {
        startActivity(appIntent())
    }

    private fun notification(): Notification {
        val cz = prefs.getBoolean("cz", true)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Bubble Island", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(this, 30, appIntent(), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 31, Intent(this, IslandService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.bubble_icon).setContentTitle("Bubble Island")
            .setContentText(if (cz) "Živé aktivity" else "Live activities")
            .setOngoing(true).setContentIntent(open)
            .addAction(Notification.Action.Builder(null, if (cz) "Zastavit" else "Stop", stop).build())
            .build()
    }

    companion object {
        private const val CHANNEL = "island"
        private const val STOP = "com.bubble.intelligence.STOP_ISLAND"
        internal val running = MutableStateFlow(false)
    }
}

private data class IslandSnapshot(
    val navigation: Navigation? = null,
    val playback: Playback? = null,
    val charging: Int? = null,
    val timer: TimerActivity? = null
)
