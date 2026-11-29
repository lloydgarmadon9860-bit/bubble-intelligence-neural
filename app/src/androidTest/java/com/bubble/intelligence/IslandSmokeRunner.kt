package com.bubble.intelligence

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.TimeUnit
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings

/**
 * Run on an unlocked Android test device with the app's overlay permission granted.
 * Battery simulation is reset on exit.
 */
class IslandSmokeRunner : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val results = Bundle()
        var outcome = Activity.RESULT_CANCELED
        var activity: Activity? = null
        var service: Intent? = null
        try {
            val app = targetContext
            val sample = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
            val (crop, color) = extractCircle(sample, listOf(Offset(.2f, .2f), Offset(.8f, .2f), Offset(.2f, .8f)))
            check(color == "#FF0000" && crop.width in 27..30 && crop.getPixel(crop.width - 2, crop.height - 2) == Color.TRANSPARENT)
            crop.recycle()
            sample.recycle()
            sendStatus(0, Bundle().apply { putString("stream", "\nPASS Circle crop and color\n") })
            val textImage = Bitmap.createBitmap(720, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
            try {
                Canvas(textImage).drawText("BUBBLE VISION 123", 32f, 118f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = Color.BLACK
                    textSize = 56f
                })
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                try {
                    val text = Tasks.await(recognizer.process(InputImage.fromBitmap(textImage, 0)), 35, TimeUnit.SECONDS).text
                    check("BUBBLE VISION" in text) { "Offline OCR did not recover the test label" }
                } finally {
                    recognizer.close()
                }
            } finally {
                textImage.recycle()
            }
            sendStatus(0, Bundle().apply { putString("stream", "\nPASS bundled OCR over generated text\n") })
            MemoryVault(app).use { vault ->
                val marker = "bubble-smoke-" + java.util.UUID.randomUUID()
                vault.save(null, marker)
                val note = vault.list().single { it.text == marker }
                try {
                    vault.save(note.id, marker + "-edit")
                    check(vault.list().any { it.id == note.id && it.text == marker + "-edit" })
                } finally {
                    vault.delete(note.id)
                }
                check(vault.list().none { it.id == note.id })
            }
            sendStatus(0, Bundle().apply { putString("stream", "\nPASS encrypted note save, edit and delete\n") })
            check(Settings.canDrawOverlays(app)) { "Grant overlay permission in the test environment" }
            shell("dumpsys battery unplug")
            app.getSharedPreferences("bubble", 0).edit().putBoolean("onboarded", true)
                .putBoolean("eco", true).putBoolean("islandHideIdle", false).putBoolean("islandMedia", false)
                .putBoolean("islandNavigation", false).putInt("islandSize", 100)
                .putInt("islandOffset", 0).commit()
            activity = startActivitySync(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            service = Intent(app, IslandService::class.java)
            val screen = activity
            val overlay = service
            runOnMainSync { screen.startForegroundService(overlay) }
            assertWindow("compact") { window -> window.contains("w=68") || window.contains("68x34") }
            runOnMainSync { screen.startActivity(Intent(Settings.ACTION_SETTINGS)) }
            waitUntil("Settings foreground") {
                shell("dumpsys activity activities").lineSequence().any {
                    it.contains("ResumedActivity") && it.contains("com.android.settings")
                }
            }
            assertWindow("overlay over Settings") { window -> window.contains("w=68") || window.contains("68x34") }
            shell("dumpsys battery set level 63")
            shell("dumpsys battery set ac 1")
            assertWindow("charging switches to live activity") { window ->
                window.contains("w=164") || window.contains("164x34")
            }
            runOnMainSync { screen.stopService(overlay) }
            waitUntil("overlay stop") { islandWindow().isEmpty() }
            results.putString("stream", "\nPASS compact Island, overlay above Settings, charging, stop\n")
            outcome = Activity.RESULT_OK
        } catch (failure: Throwable) {
            results.putString("stream", "\nFAIL: ${failure.message}\n${islandWindow()}\n")
        } finally {
            runCatching { shell("dumpsys battery reset") }
            if (activity != null && service != null) {
                val screen = activity
                val overlay = service
                runOnMainSync { screen.stopService(overlay); screen.finish() }
            }
        }
        finish(outcome, results)
    }

    private fun assertWindow(description: String, expected: (String) -> Boolean) {
        waitUntil(description) { expected(islandWindow()) }
        sendStatus(0, Bundle().apply { putString("stream", "\nPASS $description\n") })
    }

    private fun islandWindow(): String {
        val windows = shell("dumpsys window windows")
        return windows.lineSequence().dropWhile { !it.contains("Window #") || !it.contains("Bubble Island") }
            .take(23).joinToString("\n")
    }

    private fun waitUntil(description: String, condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + 24_000L
        while (SystemClock.elapsedRealtime() < end) {
            if (condition()) return
            SystemClock.sleep(500)
        }
        error("Timed out waiting for $description")
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText() }
}
