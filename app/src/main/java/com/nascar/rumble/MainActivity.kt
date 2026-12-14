package com.nascar.rumble

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.KeyEvent
import android.view.InputDevice
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.AdapterView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import kotlin.concurrent.thread

class MainActivity : Activity(), SurfaceHolder.Callback {
    private val bgColor = 0xFF10131B.toInt()
    private val panel = 0xFF1B2230.toInt()
    private val white = 0xFFF5F7FA.toInt()
    private val muted = 0xFF9AA7B8.toInt()
    private val accent = 0xFFFFC247.toInt()

    private var runtimeStatus: TextView? = null
    private var selectedGame: Uri? = null
    private val gamePrefs by lazy { getSharedPreferences("game_library", MODE_PRIVATE) }
    private var selectedGameLabel: TextView? = null
    private var gameplaySurface: SurfaceView? = null
    private var controlsOverlay: GameplayControlsOverlay? = null
    private var audioTrack: AudioTrack? = null
    @Volatile private var audioRunning = false
    @Volatile private var audioThread: Thread? = null
    @Volatile private var activityDestroyed = false
    private var gameLoadInProgress = false
    @Volatile private var currentSaveStatePath: String? = null
    private var runtimeMessage = "CORE RUNTIME CHECK PENDING"
    private var nativeHostLoaded = false
    private var nativeCoreReady = false
    private val nativeLifecycleLock = Any()
    // Keep touch and physical input sources independent so releasing one source
    // cannot cancel a button still held by the other source.
    private val touchButtons = mutableSetOf<String>()
    private val physicalKeyButtons = mutableSetOf<String>()
    private val physicalAxisButtons = mutableSetOf<String>()
    private var lastMotionDiagnostic = ""
    private val controllerMappingStore by lazy { ControllerMappingStore(this) }
    private var controllerCaptureAction: String? = null
    private var controllerCaptureStatus: TextView? = null
    private var controllerAnalogStatus: TextView? = null

    private fun controllerProfileId() = controllerMappingStore.profileFor(selectedGame?.toString())

    private external fun probeCore(nativeLibraryDir: String, filesDirectory: String): String
    private external fun nativeLoadGame(gamePath: String, filesDirectory: String): String
    private external fun nativeUnloadGame()
    private external fun nativeSetButton(key: String, pressed: Boolean)
    private external fun nativeSetSurface(surface: android.view.Surface?)
    private external fun nativeStartLoop()
    private external fun nativeStopLoop()
    private external fun nativeGetAudioSampleRate(): Int
    private external fun nativePullAudio(output: ShortArray, maxFrames: Int): Int
    private external fun nativeSaveState(statePath: String): String
    private external fun nativeLoadState(statePath: String): String

    companion object {
        private const val REQUEST_GAME = 4102
        private const val KEY_LAST_GAME_URI = "last_game_uri"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        File(filesDir, "system").mkdirs()
        File(filesDir, "saves").mkdirs()
        runtimeMessage = try {
            System.loadLibrary("nara_libretro_host")
            nativeHostLoaded = true
            System.loadLibrary("pcsx_rearmed_libretro")
            probeCore(applicationInfo.nativeLibraryDir, filesDir.absolutePath).also {
                nativeCoreReady = it.startsWith("RUNTIME_PROBE_OK")
            }
        } catch (error: Throwable) {
            val failure = "${error.javaClass.simpleName}: ${error.message}"
            if (!nativeHostLoaded) "NATIVE_HOST_LOAD_FAILED: $failure"
            else "CORE_LOAD_FAILED: $failure"
        }
        android.util.Log.i("NASCAR-RUMBLE", runtimeMessage)
        restoreSelectedGame()
        showHome()
    }

    private fun showHome() {
        stopAudio()
        val root = FrameLayout(this)
        // Keep the original image proportions but anchor the crop to the top.
        // This preserves the upper-left creator branding on landscape displays.
        val background = object : ImageView(this) {
            private val topCropMatrix = Matrix()

            fun alignTopCrop() {
                val image = drawable ?: return
                if (width <= 0 || height <= 0) return
                val imageWidth = image.intrinsicWidth
                val imageHeight = image.intrinsicHeight
                if (imageWidth <= 0 || imageHeight <= 0) return

                val scale = maxOf(
                    width.toFloat() / imageWidth,
                    height.toFloat() / imageHeight
                )
                val translateX = (width - imageWidth * scale) / 2f
                topCropMatrix.setValues(floatArrayOf(
                    scale, 0f, translateX,
                    0f, scale, 0f,
                    0f, 0f, 1f
                ))
                imageMatrix = topCropMatrix
            }

            override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
                super.onSizeChanged(w, h, oldw, oldh)
                alignTopCrop()
            }
        }.apply {
            scaleType = ImageView.ScaleType.MATRIX
            contentDescription = null
            try {
                val decodeOptions = BitmapFactory.Options().apply {
                    // The launcher background is an opaque JPEG. RGB_565 halves
                    // decoded bitmap memory versus ARGB_8888 on low-memory devices.
                    inPreferredConfig = Bitmap.Config.RGB_565
                    inDither = true
                }
                assets.open("NASCAR_Rumble_Launcher_Background_Clean.jpg").use { input ->
                    val bitmap = BitmapFactory.decodeStream(input, null, decodeOptions)
                        ?: throw IllegalStateException("Launcher background decode returned null")
                    setImageBitmap(bitmap)
                    android.util.Log.i(
                        "NASCAR-RUMBLE",
                        "Launcher background decoded as RGB_565: ${bitmap.width}x${bitmap.height}"
                    )
                }
            } catch (error: Throwable) {
                android.util.Log.e("NASCAR-RUMBLE", "Launcher background could not be loaded", error)
                setBackgroundColor(bgColor)
            }
        }
        root.addView(background, FrameLayout.LayoutParams(-1, -1))
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(18), dp(24), dp(18))
            setBackgroundColor(Color.TRANSPARENT)
        }
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(20))
            setBackgroundColor(0xCC1B2230.toInt())
        }
        hero.addView(label("PLAYSTATION CLASSICS", 12f, accent, true))
        hero.addView(label("NASCAR\nRUMBLE", 38f, white, true),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        hero.addView(label("ARCADE RACING • PS1", 13f, muted, true),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        hero.addView(View(this).apply { setBackgroundColor(0xFF354052.toInt()) },
            LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(18); bottomMargin = dp(14) })
        runtimeStatus = label(runtimeMessage, 11f, if (runtimeMessage.startsWith("RUNTIME_PROBE_OK")) 0xFF72D6A0.toInt() else 0xFFFFA078.toInt(), true)
        hero.addView(runtimeStatus)
        val savedName = selectedGame?.let { runCatching { queryDisplayName(it) }.getOrNull() }
        selectedGameLabel = label(savedName?.let { "Saved game: $it" } ?: "No game image selected", 11f, muted, false)
        hero.addView(selectedGameLabel, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        hero.addView(label("Gameplay frontend: SurfaceView video, PCM audio and continuous frame loop.", 12f, muted, false),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(8), dp(4), dp(8))
        }
        actions.addView(actionButton("START GAME", true) { testSelectedGame() })
        actions.addView(actionButton("GAME LIBRARY", false) { openGamePicker() })
        actions.addView(actionButton("SETTINGS", false) { showSettings() })
        actions.addView(label("BUILD 0.1.0 • GAMEPLAY FRONTEND", 10f, muted, false).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        content.addView(hero, LinearLayout.LayoutParams(0, -1, 1.25f))
        content.addView(actions, LinearLayout.LayoutParams(0, -1, 0.75f))
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
    }

    private fun showSettings() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(32), dp(24), dp(32), dp(24))
            setBackgroundColor(bgColor)
        }
        root.addView(label("SETTINGS", 30f, white, true))
        root.addView(label("PCSX-ReARMed • ARM32 (armeabi-v7a)\nVideo: Android SurfaceView\nAudio: PCM stereo / AudioTrack\nTiming: libretro FPS pacing\nControls: touch overlay + physical gamepad", 15f, muted, false),
            LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        root.addView(actionButton("BACK", false) { showHome() },
            LinearLayout.LayoutParams(dp(220), -2).apply { topMargin = dp(24) })
        setContentView(root)
    }

    private fun openGamePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/octet-stream", "application/x-cd-image", "application/x-chd", "application/x-iso9660-image"))
        }
        try { startActivityForResult(intent, REQUEST_GAME) }
        catch (error: Exception) { Toast.makeText(this, "Unable to open file picker: ${error.message}", Toast.LENGTH_LONG).show() }
    }

    @Deprecated("Handled for compatibility with the minimum Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_GAME && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            selectedGame = uri
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: SecurityException) {}
            gamePrefs.edit().putString(KEY_LAST_GAME_URI, uri.toString()).apply()
            val name = queryDisplayName(uri)
            selectedGameLabel?.text = "Selected: $name"
            Toast.makeText(this, "Disc image selected.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun testSelectedGame() {
        if (!nativeHostLoaded || !nativeCoreReady) {
            runtimeStatus?.text = runtimeMessage
            Toast.makeText(this, runtimeMessage, Toast.LENGTH_LONG).show()
            return
        }
        val uri = selectedGame
        if (uri == null) {
            Toast.makeText(this, "Open GAME LIBRARY and select a disc image first.", Toast.LENGTH_LONG).show()
            return
        }
        if (gameLoadInProgress) return
        gameLoadInProgress = true
        runtimeStatus?.text = "COPYING IMAGE AND LOADING CORE..."
        thread(name = "game-import") {
            val result = try {
                val name = queryDisplayName(uri)
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext !in setOf("bin", "img", "iso", "chd", "pbp"))
                    throw IllegalArgumentException("Select a single-file BIN, IMG, ISO, CHD or PBP. CUE multi-file import is not supported yet.")
                val dir = File(filesDir, "games").apply { mkdirs() }
                val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val uriKey = Integer.toHexString(uri.toString().hashCode())
                val dest = File(dir, "${safe.substringBeforeLast('.', safe)}-$uriKey.${ext}")
                val expectedSize = queryDisplaySize(uri)
                val alreadyImported = dest.isFile && dest.length() > 0L && (expectedSize == null || dest.length() == expectedSize)
                if (!alreadyImported) {
                    val temp = File(dir, "${dest.name}.part")
                    temp.delete()
                    contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(temp).use { output -> input.copyTo(output) } }
                        ?: throw IllegalStateException("Android could not open the selected image.")
                    if (!temp.isFile || temp.length() == 0L || (expectedSize != null && temp.length() != expectedSize)) {
                        temp.delete()
                        throw IllegalStateException("Copied game image is incomplete.")
                    }
                    if (dest.exists()) dest.delete()
                    if (!temp.renameTo(dest)) throw IllegalStateException("Unable to finalize imported game image.")
                }
                val loadResult = synchronized(nativeLifecycleLock) {
                    if (activityDestroyed) "LOAD_CANCELLED: activity closed"
                    else if (!nativeHostLoaded || !nativeCoreReady) "NATIVE_RUNTIME_NOT_READY: $runtimeMessage"
                    else nativeLoadGame(dest.absolutePath, filesDir.absolutePath)
                }
                if (loadResult.startsWith("CORE_GAME_LOAD_OK")) {
                    val statePath = File(File(filesDir, "saves"), "${dest.name}.state").absolutePath
                    currentSaveStatePath = statePath
                    val restoreResult = runCatching { nativeLoadState(statePath) }
                        .getOrElse { "SAVE_STATE_FAILED: ${it.message}" }
                    android.util.Log.i("NASCAR-RUMBLE", "Automatic resume: $restoreResult")
                }
                loadResult
            } catch (error: Throwable) { "LOAD_FAILED: ${error.message ?: error.javaClass.simpleName}" }
            runOnUiThread {
                gameLoadInProgress = false
                if (!isFinishing && !isDestroyed) {
                    runtimeMessage = result
                    if (result.startsWith("CORE_GAME_LOAD_OK")) showGameplay()
                    else {
                        runtimeStatus?.text = result
                        Toast.makeText(this, result, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private fun showGameplay() {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val surface = SurfaceView(this)
        gameplaySurface = surface
        surface.holder.addCallback(this)
        root.addView(surface, FrameLayout.LayoutParams(-1, -1))
        // GameplayControlsOverlay applies the user's persisted 4:3 / 16:9 / Stretch choice
        // after the root has been measured. Do not overwrite that choice with a hard-coded 4:3 post().
        val overlay = GameplayControlsOverlay(this) { key, pressed -> setTouchButton(key, pressed) }
        controlsOverlay = overlay
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        val menuButton = Button(this).apply {
            text = "⚙"
            textSize = 20f
            setTextColor(Color.WHITE)
            setBackgroundColor(0x99000000.toInt())
            contentDescription = "Gameplay settings and exit"
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("NASCAR RUMBLE")
                    .setItems(arrayOf("Touch controls and layout", "Controller calibration / remapping", "Exit to launcher")) { _, which ->
                        if (which == 0) {
                            overlay.showControlSettings()
                        } else if (which == 1) {
                            showControllerMappingEditor()
                        } else {
                            if (nativeHostLoaded && nativeCoreReady) {
                                nativeStopLoop()
                                saveCurrentState()
                                nativeSetSurface(null)
                                nativeUnloadGame()
                            }
                            stopAudio()
                            overlay.release()
                            controlsOverlay = null
                            gameplaySurface = null
                            showHome()
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
        root.addView(
            menuButton,
            FrameLayout.LayoutParams(dp(58), dp(58), Gravity.TOP or Gravity.END).apply {
                topMargin = dp(16)
                marginEnd = dp(18)
            }
        )
        setContentView(root)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (nativeHostLoaded && nativeCoreReady) {
            nativeSetSurface(holder.surface)
            nativeStartLoop()
            startAudio()
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (nativeHostLoaded && nativeCoreReady) nativeSetSurface(holder.surface)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        if (nativeHostLoaded && nativeCoreReady) {
            nativeStopLoop()
            nativeSetSurface(null)
        }
        stopAudio()
    }

    private fun saveCurrentState() {
        if (!nativeHostLoaded || !nativeCoreReady) return
        val path = currentSaveStatePath ?: return
        val result = runCatching { nativeSaveState(path) }
            .getOrElse { "SAVE_STATE_FAILED: ${it.message}" }
        android.util.Log.i("NASCAR-RUMBLE", "Automatic save: $result")
    }

    private fun startAudio() {
        stopAudio()
        if (!nativeHostLoaded || !nativeCoreReady) return
        val rate = nativeGetAudioSampleRate().coerceIn(8000, 192000)
        val minBytes = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBytes <= 0) {
            android.util.Log.e("NASCAR-RUMBLE", "AudioTrack buffer query failed: $minBytes")
            return
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(maxOf(minBytes * 2, 8192))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        try {
            audioTrack = track
            audioRunning = true
            track.play()
            audioThread = thread(name = "libretro-audio") {
                try {
                    val pcm = ShortArray(1024)
                    while (audioRunning && !activityDestroyed) {
                        val frames = nativePullAudio(pcm, pcm.size / 2)
                        if (frames <= 0) {
                            Thread.sleep(2)
                            continue
                        }
                        val activeTrack = audioTrack ?: break
                        val samples = frames * 2
                        if (activeTrack.write(pcm, 0, samples, AudioTrack.WRITE_BLOCKING) < 0) break
                    }
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                } catch (error: Throwable) {
                    android.util.Log.w("NASCAR-RUMBLE", "Audio output stopped", error)
                }
            }
        } catch (error: Throwable) {
            audioRunning = false
            try { track.release() } catch (_: Throwable) {}
            audioTrack = null
            android.util.Log.e("NASCAR-RUMBLE", "Unable to start AudioTrack", error)
        }
    }

    private fun stopAudio() {
        audioRunning = false
        try { audioTrack?.pause() } catch (_: Throwable) {}
        try { audioThread?.join(300) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        audioThread = null
        try { audioTrack?.flush(); audioTrack?.release() } catch (_: Throwable) {}
        audioTrack = null
    }

    private fun restoreSelectedGame() {
        val saved = gamePrefs.getString(KEY_LAST_GAME_URI, null) ?: return
        val uri = runCatching { Uri.parse(saved) }.getOrNull()
        if (uri == null) {
            gamePrefs.edit().remove(KEY_LAST_GAME_URI).apply()
            return
        }
        val readable = runCatching { contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false }.getOrDefault(false)
        if (readable) selectedGame = uri
        else gamePrefs.edit().remove(KEY_LAST_GAME_URI).apply()
    }

    private fun queryDisplaySize(uri: Uri): Long? {
        contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && !cursor.isNull(index)) return cursor.getLong(index)
            }
        }
        return null
    }

    private fun queryDisplayName(uri: Uri): String {
        var name: String? = null
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) name = cursor.getString(index)
            }
        }
        return name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "game.bin"
    }

    private fun updateCombinedButton(key: String) {
        if (!nativeHostLoaded || !nativeCoreReady) return
        nativeSetButton(
            key,
            key in touchButtons || key in physicalKeyButtons || key in physicalAxisButtons
        )
    }

    private fun setTouchButton(key: String, pressed: Boolean) {
        if (pressed) touchButtons.add(key) else touchButtons.remove(key)
        updateCombinedButton(key)
    }

    private fun setPhysicalKeyButton(key: String, pressed: Boolean) {
        if (pressed) physicalKeyButtons.add(key) else physicalKeyButtons.remove(key)
        updateCombinedButton(key)
    }

    private fun setPhysicalAxisButton(key: String, pressed: Boolean) {
        if (pressed) physicalAxisButtons.add(key) else physicalAxisButtons.remove(key)
        updateCombinedButton(key)
    }

    private fun libretroButton(code: Int): String? = when (code) {
        KeyEvent.KEYCODE_DPAD_UP -> "UP"; KeyEvent.KEYCODE_DPAD_DOWN -> "DOWN"
        KeyEvent.KEYCODE_DPAD_LEFT -> "LEFT"; KeyEvent.KEYCODE_DPAD_RIGHT -> "RIGHT"
        // Android gamepad keycodes describe physical button positions, not the
        // printed Xbox letter. RetroPad uses B=south, A=east, Y=west, X=north.
        KeyEvent.KEYCODE_BUTTON_A -> "B"
        KeyEvent.KEYCODE_BUTTON_B -> "A"
        KeyEvent.KEYCODE_BUTTON_X -> "Y"
        KeyEvent.KEYCODE_BUTTON_Y -> "X"
        KeyEvent.KEYCODE_BUTTON_START -> "START"; KeyEvent.KEYCODE_BUTTON_SELECT -> "SELECT"
        KeyEvent.KEYCODE_BUTTON_L1 -> "L1"; KeyEvent.KEYCODE_BUTTON_L2 -> "L2"
        KeyEvent.KEYCODE_BUTTON_R1 -> "R1"; KeyEvent.KEYCODE_BUTTON_R2 -> "R2"
        else -> null
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val device = event.device
        val captureTarget = controllerCaptureAction
        val captureDevice = device != null && !device.isVirtual && (
            device.supportsSource(InputDevice.SOURCE_GAMEPAD) ||
                device.supportsSource(InputDevice.SOURCE_DPAD) ||
                device.supportsSource(InputDevice.SOURCE_JOYSTICK)
            )
        if (captureTarget != null && captureDevice && event.action == KeyEvent.ACTION_DOWN) {
            controllerMappingStore.bindKey(controllerProfileId(), event.keyCode, captureTarget)
            controllerCaptureAction = null
            controllerCaptureStatus?.text = "Captured keyCode ${event.keyCode} / scanCode ${event.scanCode} -> $captureTarget."
            android.util.Log.i("NASCAR-PAD", "remap profile=${controllerProfileId()} keyCode=${event.keyCode} scanCode=${event.scanCode} action=$captureTarget device=${device?.name}")
            return true
        }
        val key = controllerMappingStore.resolveKey(controllerProfileId(), event.keyCode) ?: libretroButton(event.keyCode)
        // Log physical device key events before filtering by event source. Some
        // Bluetooth pads expose DPAD key events with a combined/unexpected
        // source mask; logging first makes those cases diagnosable.
        if (device != null && !device.isVirtual) {
            android.util.Log.d(
                "NASCAR-PAD",
                "raw-key device=${device.name} id=${event.deviceId} deviceSources=0x${device.sources.toString(16)} " +
                    "eventSource=0x${event.source.toString(16)} action=${event.action} " +
                    "keyCode=${event.keyCode} scanCode=${event.scanCode} mapped=${key ?: "unmapped"}"
            )
        }
        val fromController = device != null && !device.isVirtual && (
            device.supportsSource(InputDevice.SOURCE_GAMEPAD) ||
                device.supportsSource(InputDevice.SOURCE_DPAD) ||
                device.supportsSource(InputDevice.SOURCE_JOYSTICK)
            )
        if (!fromController || key == null) return super.dispatchKeyEvent(event)
        when (event.action) {
            KeyEvent.ACTION_DOWN -> setPhysicalKeyButton(key, true)
            KeyEvent.ACTION_UP -> setPhysicalKeyButton(key, false)
            else -> return super.dispatchKeyEvent(event)
        }
        return true
    }

    private fun normalizedAxis(event: MotionEvent, axis: Int): Float {
        val device = event.device ?: return 0f
        val range = device.getMotionRange(axis, event.source)
            ?: device.getMotionRange(axis)
            ?: return 0f
        val span = range.max - range.min
        if (span <= 0f) return 0f
        return ((event.getAxisValue(axis) - range.min) / span).coerceIn(0f, 1f)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
            return super.dispatchGenericMotionEvent(event)
        }
        val device = event.device ?: return super.dispatchGenericMotionEvent(event)
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val stickX = event.getAxisValue(MotionEvent.AXIS_X)
        val stickY = event.getAxisValue(MotionEvent.AXIS_Y)
        val rightStickX = if (device.getMotionRange(MotionEvent.AXIS_RX, event.source) != null || device.getMotionRange(MotionEvent.AXIS_RX) != null) event.getAxisValue(MotionEvent.AXIS_RX) else event.getAxisValue(MotionEvent.AXIS_Z)
        val rightStickY = if (device.getMotionRange(MotionEvent.AXIS_RY, event.source) != null || device.getMotionRange(MotionEvent.AXIS_RY) != null) event.getAxisValue(MotionEvent.AXIS_RY) else event.getAxisValue(MotionEvent.AXIS_RZ)
        val profile = controllerProfileId()
        val rightEnabled = controllerMappingStore.rightEnabled(profile)
        val rightDeadzone = controllerMappingStore.rightDeadzone(profile)
        val rightDownAction = controllerMappingStore.rightDownAction(profile)
        // Additive right-stick mapping: UP=Cross/gas, DOWN=Square or Circle.
        // It is disabled by default so the existing JK02 profile remains unchanged.
        setPhysicalAxisButton("B", rightEnabled && rightStickY < -rightDeadzone)
        setPhysicalAxisButton("Y", rightEnabled && rightDownAction == "Y" && rightStickY > rightDeadzone)
        setPhysicalAxisButton("A", rightEnabled && rightDownAction == "A" && rightStickY > rightDeadzone)

        // Support both a digital hat and the left stick. A neutral axis is
        // ignored; the 0.55 threshold adds a small dead zone against drift.
        setPhysicalAxisButton("LEFT", hatX < -0.55f || stickX < -0.55f)
        setPhysicalAxisButton("RIGHT", hatX > 0.55f || stickX > 0.55f)
        setPhysicalAxisButton("UP", hatY < -0.55f || stickY < -0.55f)
        setPhysicalAxisButton("DOWN", hatY > 0.55f || stickY > 0.55f)

        // Android exposes triggers as axes on many Xbox-style pads. Some devices
        // also emit L2/R2 KeyEvents, so the two sources are merged above.
        val leftTrigger = maxOf(
            normalizedAxis(event, MotionEvent.AXIS_LTRIGGER),
            normalizedAxis(event, MotionEvent.AXIS_BRAKE)
        )
        val rightTrigger = maxOf(
            normalizedAxis(event, MotionEvent.AXIS_RTRIGGER),
            normalizedAxis(event, MotionEvent.AXIS_GAS)
        )
        setPhysicalAxisButton("L2", leftTrigger > 0.55f)
        setPhysicalAxisButton("R2", rightTrigger > 0.55f)

        val snapshot = "device=${device.name} id=${event.deviceId} source=0x${event.source.toString(16)} " +
            "hat=($hatX,$hatY) left=($stickX,$stickY) right=($rightStickX,$rightStickY) triggers=($leftTrigger,$rightTrigger) " +
            "rightMap=$rightEnabled deadzone=$rightDeadzone down=$rightDownAction"
        controllerAnalogStatus?.text = "Right analog X: " + "%.2f".format(rightStickX) + "   Y: " + "%.2f".format(rightStickY) +
            "\nDeadzone: " + (rightDeadzone * 100).toInt() + "%   Profile: $profile"
        if (snapshot != lastMotionDiagnostic) {
            lastMotionDiagnostic = snapshot
            android.util.Log.d("NASCAR-PAD", "motion $snapshot")
        }
        return true
    }

    private fun showControllerMappingEditor() {
        val profile = controllerProfileId()
        val actions = listOf("UP", "DOWN", "LEFT", "RIGHT", "X", "A", "B", "Y", "L1", "L2", "R1", "R2", "START", "SELECT")
        var selectedAction = "B"
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        val intro = TextView(this).apply {
            text = "Tap a button on the controller diagram, then capture the next physical controller button. Overrides are saved only for this selected game; untouched buttons keep the existing JK02 baseline."
            setTextColor(0xFFE3EAF3.toInt())
            textSize = 13f
        }
        panel.addView(intro)
        var selectedLabelRef: TextView? = null
        val diagram = ControllerDiagramView(this) { action ->
            selectedAction = action
            selectedLabelRef?.text = "Selected action: $action"
            controllerCaptureStatus?.text = "Selected $action. Tap Capture next input, then press the matching physical button."
        }
        panel.addView(diagram, LinearLayout.LayoutParams(-1, dp(210)).apply { topMargin = dp(10); bottomMargin = dp(8) })
        val selectedLabel = TextView(this).apply {
            text = "Selected action: $selectedAction"
            setTextColor(0xFFFFC247.toInt())
            textSize = 14f
        }
        selectedLabelRef = selectedLabel
        panel.addView(selectedLabel)
        val actionPicker = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, actions)
            setSelection(actions.indexOf(selectedAction))
        }
        panel.addView(actionPicker)
        actionPicker.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedAction = actions[position]
                diagram.selectedAction = selectedAction
                selectedLabel.text = "Selected action: $selectedAction"
            }
        }
        val captureStatus = TextView(this).apply {
            text = "No input capture active."
            setTextColor(0xFFB9C5D4.toInt())
            textSize = 12f
        }
        controllerCaptureStatus = captureStatus
        panel.addView(captureStatus)
        val captureButton = Button(this).apply {
            text = "CAPTURE NEXT CONTROLLER INPUT"
            setOnClickListener {
                controllerCaptureAction = selectedAction
                captureStatus.text = "Listening for a physical button for $selectedAction…"
            }
        }
        panel.addView(captureButton)

        val currentOverrides = controllerMappingStore.overrides(profile)
        val overridesLabel = TextView(this).apply {
            text = if (currentOverrides.isEmpty()) "Custom button bindings: none (using baseline mapping)"
            else "Custom button bindings: " + currentOverrides.entries.sortedBy { it.key }.joinToString { "keyCode ${it.key} → ${it.value}" }
            setTextColor(0xFFB9C5D4.toInt())
            textSize = 12f
        }
        panel.addView(overridesLabel)

        val analogTitle = TextView(this).apply {
            text = "RIGHT ANALOG STICK"
            setTextColor(0xFFFFC247.toInt())
            textSize = 14f
            setPadding(0, dp(14), 0, dp(4))
        }
        panel.addView(analogTitle)
        val analogSwitch = Switch(this).apply {
            text = "Enable right stick: UP = GAS (Cross), DOWN = brake/reverse"
            setTextColor(0xFFE3EAF3.toInt())
            isChecked = controllerMappingStore.rightEnabled(profile)
        }
        panel.addView(analogSwitch)
        val deadzoneLabel = TextView(this).apply {
            text = "Deadzone: ${(controllerMappingStore.rightDeadzone(profile) * 100).toInt()}%"
            setTextColor(0xFFE3EAF3.toInt())
        }
        panel.addView(deadzoneLabel)
        val deadzoneSeek = SeekBar(this).apply {
            max = 40
            progress = (controllerMappingStore.rightDeadzone(profile) * 100).toInt() - 5
        }
        panel.addView(deadzoneSeek)
        deadzoneSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                deadzoneLabel.text = "Deadzone: ${progress + 5}%"
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })
        val downLabel = TextView(this).apply {
            text = "Right stick DOWN action"
            setTextColor(0xFFE3EAF3.toInt())
        }
        panel.addView(downLabel)
        val downPicker = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("Square: brake / reverse", "Circle: brake"))
            setSelection(if (controllerMappingStore.rightDownAction(profile) == "A") 1 else 0)
        }
        panel.addView(downPicker)
        val analogStatus = TextView(this).apply {
            text = "Move the right stick to see live X/Y values."
            setTextColor(0xFFB9C5D4.toInt())
            textSize = 12f
            setPadding(0, dp(8), 0, 0)
        }
        controllerAnalogStatus = analogStatus
        panel.addView(analogStatus)
        val profileLabel = TextView(this).apply {
            text = "Active profile: $profile"
            setTextColor(0xFF8FA0B5.toInt())
            textSize = 11f
            setPadding(0, dp(8), 0, 0)
        }
        panel.addView(profileLabel)
        val scroll = ScrollView(this).apply { addView(panel) }
        val dialog = AlertDialog.Builder(this)
            .setTitle("JK02 controller calibration")
            .setView(scroll)
            .setPositiveButton("Save profile", null)
            .setNeutralButton("Reset profile", null)
            .setNegativeButton("Close", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                controllerMappingStore.setRightEnabled(profile, analogSwitch.isChecked)
                controllerMappingStore.setRightDeadzone(profile, deadzoneSeek.progress + 5)
                controllerMappingStore.setRightDownAction(profile, if (downPicker.selectedItemPosition == 1) "A" else "Y")
                controllerCaptureAction = null
                dialog.dismiss()
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                controllerCaptureAction = null
                controllerMappingStore.reset(profile)
                dialog.dismiss()
                showControllerMappingEditor()
            }
        }
        dialog.setOnDismissListener {
            controllerCaptureAction = null
            controllerCaptureStatus = null
            controllerAnalogStatus = null
        }
        dialog.show()
    }

    override fun onPause() {
        // Cancel overlay pointer IDs as well as native button state. Otherwise a
        // finger held during app-switch could leave a stale pointer that prevents
        // the next gas/steering press from generating a fresh DOWN transition.
        controlsOverlay?.cancelActivePresses()
        touchButtons.clear()
        physicalKeyButtons.clear()
        physicalAxisButtons.clear()
        if (nativeHostLoaded && nativeCoreReady) {
            listOf("UP", "DOWN", "LEFT", "RIGHT", "A", "B", "X", "Y", "START", "SELECT", "L1", "L2", "R1", "R2").forEach { nativeSetButton(it, false) }
            nativeStopLoop()
        }
        saveCurrentState()
        stopAudio()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (nativeHostLoaded && nativeCoreReady && gameplaySurface?.holder?.surface?.isValid == true) {
            nativeSetSurface(gameplaySurface!!.holder.surface)
            nativeStartLoop()
            startAudio()
        }
    }

    override fun onDestroy() {
        activityDestroyed = true
        try {
            if (nativeHostLoaded && nativeCoreReady) {
                nativeStopLoop()
                saveCurrentState()
                synchronized(nativeLifecycleLock) { nativeUnloadGame() }
            }
            stopAudio()
            controlsOverlay?.release()
        } catch (_: Throwable) {}
        super.onDestroy()
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }

    private fun actionButton(value: String, primary: Boolean, click: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = true
        textSize = 14f
        setTextColor(if (primary) 0xFF171A20.toInt() else white)
        setBackgroundTintList(android.content.res.ColorStateList.valueOf(if (primary) accent else 0xFF303B4D.toInt()))
        layoutParams = LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(12) }
        setOnClickListener { click() }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
