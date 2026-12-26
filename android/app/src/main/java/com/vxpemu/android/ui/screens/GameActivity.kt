package com.vxpemu.android.ui.screens

import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.vxpemu.android.R
import com.vxpemu.android.data.AppSettings
import com.vxpemu.android.emulator.GameRuntime
import com.vxpemu.android.emulator.NativeBridge
import com.vxpemu.android.ui.components.EmulatorView
import com.vxpemu.android.ui.components.KeypadPanel
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.LockSupport

class GameActivity : AppCompatActivity() {
    private lateinit var settings: AppSettings
    private lateinit var emulatorView: EmulatorView
    private lateinit var keypadPanel: KeypadPanel
    private lateinit var status: TextView
    private lateinit var gameName: String
    private var gameUri: String? = null
    private var fileName: String? = null
    private var gameKey: String? = null
    private var prepared: GameRuntime.PreparedGame? = null
    private var loaded = false
    private val running = AtomicBoolean(true)
    private val paused = AtomicBoolean(false)
    private val fatalShown = AtomicBoolean(false)
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private var frameThread: Thread? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_game)
        settings = AppSettings(this)
        emulatorView = findViewById(R.id.emulator_view)
        keypadPanel = findViewById(R.id.keypad_panel)
        status = findViewById(R.id.game_status)
        gameName = intent.getStringExtra(EXTRA_GAME_NAME) ?: getString(R.string.game)
        gameUri = intent.getStringExtra(EXTRA_GAME_URI)
        fileName = intent.getStringExtra(EXTRA_FILE_NAME)
        gameKey = intent.getStringExtra(EXTRA_GAME_KEY)
        findViewById<TextView>(R.id.game_title).text = gameName
        findViewById<ImageButton>(R.id.back_button).setOnClickListener { finish() }
        findViewById<MaterialButton>(R.id.save_state_button).setOnClickListener { saveState() }
        findViewById<MaterialButton>(R.id.load_state_button).setOnClickListener { loadState() }
        findViewById<MaterialButton>(R.id.restart_button).setOnClickListener { restartGame() }
        if (settings.keepAwake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        updateControlVisibility()

        val initializationError = NativeBridge.initialize(this)
        if (initializationError.isNotEmpty()) {
            showFatal(initializationError)
            return
        }
        if (gameUri == null || fileName == null || gameKey == null) {
            showFatal("The game information is missing")
            return
        }
        ioExecutor.execute { prepareAndLoad() }
    }

    private fun prepareAndLoad() {
        try {
            val current = preparedGame()
            if (!running.get()) return
            prepared = current
            val error = NativeBridge.nativeLoadGame(
                current.packageFile.absolutePath,
                current.saveDirectory.absolutePath,
                settings.virtualKeypad,
                settings.persistence,
                isLandscape(),
            )
            if (error.isNotEmpty()) {
                showFatal(error)
                return
            }
            loaded = true
            runOnUiThread {
                if (running.get()) status.setText(R.string.loading_game)
            }
            startFrameLoop()
        } catch (error: Exception) {
            showFatal(error.message ?: "The game could not be prepared")
        }
    }

    private fun preparedGame(): GameRuntime.PreparedGame = GameRuntime.prepare(
        this,
        gameUri!!,
        fileName!!,
        gameKey!!,
        AppSettings.ScreenProfile.fromId(settings.screenProfile),
    )

    private fun startFrameLoop() {
        if (frameThread?.isAlive == true) return
        frameThread = Thread({
            while (running.get()) {
                if (paused.get()) {
                    LockSupport.parkNanos(50_000_000)
                    continue
                }
                val started = System.nanoTime()
                val advanced = NativeBridge.nativeRunFrame()
                if (!advanced) break
                runOnUiThread {
                    if (running.get() && !isDestroyed) emulatorView.updateFrame()
                }
                val remaining = FRAME_NANOS - (System.nanoTime() - started)
                if (remaining > 0) LockSupport.parkNanos(remaining)
            }
        }, "VxpEmu frames")
        frameThread?.start()
    }

    private fun saveState() {
        val current = prepared ?: return
        if (!loaded) return
        ioExecutor.execute {
            val error = NativeBridge.nativeSaveState(current.stateFile.absolutePath)
            showMessage(if (error.isEmpty()) getString(R.string.state_saved) else error)
        }
    }

    private fun loadState() {
        val current = prepared ?: return
        if (!loaded) return
        ioExecutor.execute {
            val error = NativeBridge.nativeLoadState(current.stateFile.absolutePath)
            showMessage(if (error.isEmpty()) getString(R.string.state_loaded) else error)
        }
    }

    private fun restartGame() {
        if (!loaded) return
        ioExecutor.execute {
            NativeBridge.nativeClearInput()
            if (!NativeBridge.nativeResetGame()) showMessage("The game could not be restarted")
        }
    }

    private fun showMessage(message: String) {
        runOnUiThread {
            if (!isDestroyed) Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showFatal(message: String) {
        if (!fatalShown.compareAndSet(false, true)) return
        runOnUiThread {
            if (isDestroyed) return@runOnUiThread
            status.text = message
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.game_error)
                .setMessage(message)
                .setPositiveButton(R.string.back) { _, _ -> finish() }
                .setNegativeButton("Retry") { _, _ -> recreate() }
                .setCancelable(false)
                .show()
        }
    }

    private fun updateControlVisibility() {
        keypadPanel.visibility = if (settings.virtualKeypad) View.GONE else View.VISIBLE
    }

    private fun isLandscape(): Boolean = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        NativeBridge.nativeSetOrientation(newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE)
        updateControlVisibility()
    }

    override fun onPause() {
        paused.set(true)
        clearInputSafely()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        paused.set(false)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) clearInputSafely()
    }

    private fun clearInputSafely() {
        try {
            NativeBridge.nativeClearInput()
        } catch (_: Throwable) {
            // The activity may be closing before native initialization finishes.
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val mapping = keyMapping(event.keyCode) ?: return super.dispatchKeyEvent(event)
        when (event.action) {
            KeyEvent.ACTION_DOWN -> if (event.repeatCount == 0) setKey(mapping, true)
            KeyEvent.ACTION_UP -> setKey(mapping, false)
        }
        return true
    }

    private fun setKey(mapping: KeyMapping, pressed: Boolean) {
        try {
            if (mapping.keyboard) NativeBridge.nativeSetKeyboard(mapping.id, pressed)
            else NativeBridge.nativeSetPad(mapping.id, pressed)
        } catch (_: Throwable) {
            // Ignore input arriving during native shutdown.
        }
    }

    override fun onDestroy() {
        running.set(false)
        paused.set(true)
        frameThread?.interrupt()
        clearInputSafely()
        ioExecutor.execute {
            try {
                if (loaded) NativeBridge.nativeUnloadGame()
            } catch (_: Throwable) {
                // Native teardown is best effort during activity destruction.
            } finally {
                ioExecutor.shutdown()
            }
        }
        super.onDestroy()
    }

    private data class KeyMapping(val id: Int, val keyboard: Boolean)

    private fun keyMapping(keyCode: Int): KeyMapping? = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP -> KeyMapping(4, false)
        KeyEvent.KEYCODE_DPAD_DOWN -> KeyMapping(5, false)
        KeyEvent.KEYCODE_DPAD_LEFT -> KeyMapping(6, false)
        KeyEvent.KEYCODE_DPAD_RIGHT -> KeyMapping(7, false)
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> KeyMapping(3, false)
        KeyEvent.KEYCODE_X -> KeyMapping(120, true)
        KeyEvent.KEYCODE_Z -> KeyMapping(122, true)
        KeyEvent.KEYCODE_S -> KeyMapping(115, true)
        KeyEvent.KEYCODE_A -> KeyMapping(97, true)
        KeyEvent.KEYCODE_STAR -> KeyMapping(9, false)
        KeyEvent.KEYCODE_POUND -> KeyMapping(1, false)
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> KeyMapping(48 + keyCode - KeyEvent.KEYCODE_0, true)
        else -> null
    }

    companion object {
        const val EXTRA_GAME_URI = "game_uri"
        const val EXTRA_FILE_NAME = "file_name"
        const val EXTRA_GAME_KEY = "game_key"
        const val EXTRA_GAME_NAME = "game_name"
        private const val FRAME_NANOS = 1_000_000_000L / 30L
    }
}
