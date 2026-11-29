package com.bubble.intelligence

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.roundToInt

class ScreenCaptureService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var ready = false
    private var density = 0

    private val callback = object : MediaProjection.Callback() {
        override fun onStop() {
            if (state.value is CaptureState.Active) state.value = CaptureState.Idle
            stopSelf()
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width <= 0 || height <= 0) return
            runCatching {
                val surface = newReader(width, height).surface
                display?.resize(reader!!.width, reader!!.height, density)
                display?.surface = surface
            }.onFailure { fail() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) {
            state.value = CaptureState.Idle
            stopSelf()
            return START_NOT_STICKY
        }
        if (projection != null) return START_NOT_STICKY
        val consent = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra(CONSENT, Intent::class.java)
            else @Suppress("DEPRECATION") intent?.getParcelableExtra<Intent>(CONSENT)
        if (consent == null) {
            fail()
            return START_NOT_STICKY
        }
        try {
            val notice = notification()
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            else startForeground(NOTIFICATION_ID, notice)
            val media = getSystemService(MediaProjectionManager::class.java)
            val session = checkNotNull(media.getMediaProjection(Activity.RESULT_OK, consent))
            projection = session
            session.registerCallback(callback, main)
            val metrics = resources.displayMetrics
            val bounds = if (Build.VERSION.SDK_INT >= 30) getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds else null
            density = metrics.densityDpi
            val surface = newReader(bounds?.width() ?: metrics.widthPixels, bounds?.height() ?: metrics.heightPixels).surface
            display = checkNotNull(session.createVirtualDisplay("Bubble Circle", reader!!.width, reader!!.height,
                density, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, surface, null, main))
            state.value = CaptureState.Active
            main.postDelayed({ ready = true }, 5500)
            main.postDelayed({ if (state.value is CaptureState.Active) fail() }, 12000)
        } catch (_: RuntimeException) {
            fail()
        }
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        val czech = getSharedPreferences("bubble", 0).getBoolean("cz", true)
        fun tr(cs: String, en: String) = if (czech) cs else en
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Bubble Circle", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 12, Intent(this, ScreenCaptureService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.bubble_icon)
            .setContentTitle(tr("Bubble zachytává obrazovku", "Bubble is capturing the screen"))
            .setContentText(tr("Jeden snímek po 6 sekundách", "One screenshot after 6 seconds")).setOngoing(true)
            .addAction(Notification.Action.Builder(null, tr("Zastavit", "Stop"), stop).build()).build()
    }

    private fun newReader(width: Int, height: Int): ImageReader {
        val scale = (1440f / maxOf(width, height)).coerceAtMost(1f)
        val replacement = ImageReader.newInstance((width * scale).roundToInt().coerceAtLeast(1),
            (height * scale).roundToInt().coerceAtLeast(1), PixelFormat.RGBA_8888, 2)
        val previous = reader
        reader = replacement
        replacement.setOnImageAvailableListener(::receive, main)
        if (previous != null) main.post { previous.close() }
        return replacement
    }

    private fun receive(source: ImageReader) {
        if (reader !== source) return
        try {
            source.acquireLatestImage()?.use { image ->
                if (!ready || state.value !is CaptureState.Active) return
                val plane = image.planes[0]
                val padded = Bitmap.createBitmap(plane.rowStride / plane.pixelStride, image.height, Bitmap.Config.ARGB_8888)
                padded.copyPixelsFromBuffer(plane.buffer)
                val frame = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
                if (padded !== frame) padded.recycle()
                state.value = CaptureState.Frame(frame)
                stopSelf()
            }
        } catch (_: RuntimeException) {
            fail()
        }
    }

    private fun fail() {
        state.value = CaptureState.Failed
        stopSelf()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        display?.release()
        reader?.close()
        projection?.unregisterCallback(callback)
        projection?.stop()
        if (state.value is CaptureState.Active) state.value = CaptureState.Idle
        super.onDestroy()
    }

    companion object {
        internal const val CONSENT = "capture_consent"
        private const val STOP = "stop_capture"
        private const val CHANNEL = "bubble_capture"
        private const val NOTIFICATION_ID = 741
        internal val state = MutableStateFlow<CaptureState>(CaptureState.Idle)
    }
}

internal sealed interface CaptureState {
    data object Idle : CaptureState
    data object Active : CaptureState
    data object Failed : CaptureState
    data class Frame(val bitmap: Bitmap) : CaptureState
}
