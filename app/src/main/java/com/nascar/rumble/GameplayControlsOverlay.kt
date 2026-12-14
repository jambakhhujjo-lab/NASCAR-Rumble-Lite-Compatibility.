package com.nascar.rumble

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.input.InputManager
import android.os.Build
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.RadioButton
import android.widget.SeekBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.AdapterView
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min
import kotlin.math.hypot

/**
 * Draggable PlayStation touch controls.
 *
 * Positions, visibility, size, opacity and display ratio are persisted locally.
 * Physical gamepad mapping is intentionally handled by MainActivity, not here.
 */
class GameplayControlsOverlay(
    context: Context,
    private val onControl: (String, Boolean) -> Unit
) : FrameLayout(context), InputManager.InputDeviceListener {

    private val inputManager = context.getSystemService(Context.INPUT_SERVICE) as InputManager
    private val prefs = context.getSharedPreferences("gameplay_controls", Context.MODE_PRIVATE)
    private val controls = linkedMapOf<String, TextView>()
    private val defaultPositions = linkedMapOf<String, Pair<Float, Float>>()
    private val psDefaultPositions = linkedMapOf<String, Pair<Float, Float>>()
    private var layoutMode = prefs.getString("layout_mode", "new") ?: "new"
    private var editMode = false
    private var buttonSize = prefs.getInt("button_size", 54).coerceIn(38, 82)
    private var buttonOpacity = prefs.getInt("button_opacity", 78).coerceIn(25, 100)
    private val activePointers = mutableMapOf<String, MutableSet<Int>>()

    init {
        isClickable = false
        isFocusable = false
        clipChildren = false
        clipToPadding = false
        setBackgroundColor(Color.TRANSPARENT)
        buildControls()
        inputManager.registerInputDeviceListener(this, null)
        refreshVisibility()
    }

    private fun buildControls() {
        // Phone/tablet landscape racing layout. Coordinates are normalized to
        // the measured game viewport, so 20:9 phones and 16:10 tablets adapt
        // without fixed pixel positions or controls drifting into letterboxes.
        // D-pad LEFT/RIGHT are the only steering buttons. UP is repurposed as
        // the game's documented horn action. DOWN is available in the classic PS layout.
        addControl("UP", "📣", 0.025f, 0.035f, 54, 0xC05B456D.toInt())
        addControl("LEFT", "◀", 0.035f, 0.70f, 72, 0xC02D659B.toInt())
        addControl("RIGHT", "▶", 0.185f, 0.70f, 72, 0xC02D659B.toInt())
        addControl("DOWN", "▼", 0.105f, 0.84f, 64, 0xC02D659B.toInt())

        // Left-side shoulder icons sit above steering; right-side shoulder
        // icons sit above the pedals. Native PlayStation action IDs are unchanged.
        addControl("L1", "▣\nHUD", 0.035f, 0.36f, 54, 0xC044648F.toInt())
        addControl("L2", "◉\nVIEW", 0.185f, 0.36f, 54, 0xC044648F.toInt())
        addControl("R1", "▱\nMIRROR", 0.715f, 0.36f, 54, 0xC044648F.toInt())
        addControl("R2", "⚡\nPOWER", 0.865f, 0.36f, 54, 0xC08A6330.toInt())

        // The new racing layout shows two pedals. The classic PS layout also exposes
        // Circle brake and Triangle reset in the familiar four-button diamond.
        addControl("Y", "■\nBRAKE", 0.715f, 0.70f, 70, 0xC08D3F50.toInt())
        addControl("B", "✕\nGAS", 0.865f, 0.70f, 82, 0xC02D815B.toInt())
        addControl("A", "○\nBRAKE", 0.825f, 0.84f, 68, 0xC08D3F50.toInt())
        addControl("X", "△\nRESET", 0.825f, 0.56f, 68, 0xC044648F.toInt())
        controls["Y"]?.text = "□\nBRAKE"

        // Start, layout switch and Select form a centred, thumb-reachable row.
        addControl("SELECT", "SELECT", 0.37f, 0.035f, 56, compact = true)
        addControl("LAYOUT", "🎮", 0.48f, 0.035f, 54, 0xC06A4C91.toInt())
        addControl("START", "START", 0.59f, 0.035f, 56, compact = true)

        psDefaultPositions.putAll(mapOf(
            "UP" to (0.12f to 0.54f), "DOWN" to (0.12f to 0.86f),
            "LEFT" to (0.025f to 0.70f), "RIGHT" to (0.215f to 0.70f),
            "L1" to (0.025f to 0.32f), "L2" to (0.215f to 0.32f),
            "R1" to (0.715f to 0.32f), "R2" to (0.865f to 0.32f),
            "Y" to (0.68f to 0.70f), "B" to (0.92f to 0.70f),
            "X" to (0.80f to 0.54f), "A" to (0.80f to 0.86f),
            "SELECT" to (0.37f to 0.035f), "LAYOUT" to (0.48f to 0.035f),
            "START" to (0.59f to 0.035f)
        ))
    }

    private fun addControl(
        key: String,
        caption: String,
        defaultX: Float,
        defaultY: Float,
        baseSize: Int,
        tint: Int = 0xB52A3445.toInt(),
        compact: Boolean = false
    ) {
        defaultPositions[key] = defaultX to defaultY
        val view = TextView(context).apply {
            text = caption
            textSize = when {
                compact -> 11f
                caption.contains("\n") -> 11f
                caption == "📣" -> 25f
                caption.length > 1 -> 14f
                else -> 24f
            }
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            alpha = buttonOpacity / 100f
            background = roundedBackground(tint)
            isClickable = true
            isFocusable = true
            contentDescription = when (key) {
                "UP" -> "Horn"
                "LEFT" -> "Steer left"
                "RIGHT" -> "Steer right"
                "L1" -> "HUD toggle"
                "L2" -> "Display and camera view"
                "R1" -> "Rearview mirror"
                "R2" -> "Launch power-up"
                "Y" -> "Brake and reverse"
                "B" -> "Accelerate"
                "SELECT" -> "Select"
                "START" -> "Start or pause"
                "LAYOUT" -> "Switch between classic PlayStation and new touch layouts"
                "DOWN" -> "D-pad down"
                "A" -> "Circle action"
                "X" -> "Triangle action"
                else -> "Game control $caption"
            }
            tag = baseSize
            setOnTouchListener { v, event ->
                if (editMode) {
                    handleDrag(key, v, event)
                } else {
                    handlePress(key, v, event)
                }
            }
        }
        controls[key] = view
        addView(view, LayoutParams(dp(baseSize), dp(if (compact) 22 else baseSize), Gravity.TOP or Gravity.LEFT))
    }

    private fun roundedBackground(color: Int) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke(dp(1), 0x99FFFFFF.toInt())
    }

    private fun handlePress(key: String, view: View, event: MotionEvent): Boolean {
        if (key == "LAYOUT") {
            if (event.actionMasked == MotionEvent.ACTION_UP) toggleLayout()
            else if (event.actionMasked == MotionEvent.ACTION_DOWN) view.alpha = 1f
            else if (event.actionMasked == MotionEvent.ACTION_CANCEL) view.alpha = buttonOpacity / 100f
            return true
        }
        val pointers = activePointers.getOrPut(key) { mutableSetOf() }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val pointerId = event.getPointerId(event.actionIndex)
                val wasPressed = pointers.isNotEmpty()
                pointers.add(pointerId)
                if (!wasPressed) onControl(key, true)
                view.alpha = 1f
                view.parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                // A MOVE must never release a held control. Keep the key active
                // until the pointer that pressed this specific control is lifted.
                if (pointers.isNotEmpty()) onControl(key, true)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val pointerId = event.getPointerId(event.actionIndex)
                pointers.remove(pointerId)
                if (pointers.isEmpty()) {
                    activePointers.remove(key)
                    onControl(key, false)
                    view.alpha = buttonOpacity / 100f
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                activePointers.remove(key)
                if (pointers.isNotEmpty()) onControl(key, false)
                view.alpha = buttonOpacity / 100f
                return true
            }
        }
        return true
    }

    private var dragRawX = 0f
    private var dragRawY = 0f
    private var dragLeft = 0
    private var dragTop = 0
    private var pinchActive = false
    private var pinchStartSpan = 0f
    private var pinchStartWidth = 0
    private var pinchStartHeight = 0
    private var pinchStartLeft = 0
    private var pinchStartTop = 0
    private var pinchStartCenterX = 0f
    private var pinchStartCenterY = 0f

    private fun pointerSpan(event: MotionEvent): Float {
        if (event.pointerCount < 2) return 0f
        val dx = event.getX(1) - event.getX(0)
        val dy = event.getY(1) - event.getY(0)
        return hypot(dx, dy).coerceAtLeast(1f)
    }

    private fun pointerCenterRawX(event: MotionEvent): Float {
        val firstRaw = event.rawX
        return firstRaw + (event.getX(1) - event.getX(0)) / 2f
    }

    private fun pointerCenterRawY(event: MotionEvent): Float {
        val firstRaw = event.rawY
        return firstRaw + (event.getY(1) - event.getY(0)) / 2f
    }

    private fun persistPinchSize(key: String, view: View) {
        val lp = view.layoutParams as LayoutParams
        val density = resources.displayMetrics.density
        val actualDp = (lp.width / density).toInt()
        val storedBase = (actualDp * 54f / buttonSize.coerceAtLeast(1)).toInt().coerceIn(30, 100)
        prefs.edit().putInt("size_$key", storedBase).apply()
    }

    private fun handleDrag(key: String, view: View, event: MotionEvent): Boolean {
        val lp = view.layoutParams as LayoutParams
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pinchActive = false
                dragRawX = event.rawX
                dragRawY = event.rawY
                dragLeft = lp.leftMargin
                dragTop = lp.topMargin
                view.alpha = 1f
                view.parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2) {
                    pinchActive = true
                    pinchStartSpan = pointerSpan(event)
                    pinchStartWidth = lp.width
                    pinchStartHeight = lp.height
                    pinchStartLeft = lp.leftMargin
                    pinchStartTop = lp.topMargin
                    pinchStartCenterX = pointerCenterRawX(event)
                    pinchStartCenterY = pointerCenterRawY(event)
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (pinchActive && event.pointerCount >= 2 && pinchStartSpan > 0f) {
                    val scale = (pointerSpan(event) / pinchStartSpan).coerceIn(0.55f, 1.8f)
                    val minDp = 48
                    val maxDp = 100
                    val minPx = dp(minDp)
                    val maxPx = dp(maxDp)
                    val newWidth = (pinchStartWidth * scale).toInt().coerceIn(minPx, maxPx)
                    val aspect = if (pinchStartWidth <= 0) 1f else pinchStartHeight.toFloat() / pinchStartWidth
                    val newHeight = (newWidth * aspect).toInt().coerceAtLeast(dp(22))
                    val centerDx = pointerCenterRawX(event) - pinchStartCenterX
                    val centerDy = pointerCenterRawY(event) - pinchStartCenterY
                    lp.width = newWidth
                    lp.height = newHeight
                    val maxLeft = max(0, width - newWidth)
                    val maxTop = max(0, height - newHeight)
                    lp.leftMargin = (pinchStartLeft + centerDx - (newWidth - pinchStartWidth) / 2f)
                        .toInt().coerceIn(0, maxLeft)
                    lp.topMargin = (pinchStartTop + centerDy - (newHeight - pinchStartHeight) / 2f)
                        .toInt().coerceIn(0, maxTop)
                    view.layoutParams = lp
                } else if (!pinchActive) {
                    val maxLeft = max(0, width - view.width)
                    val maxTop = max(0, height - view.height)
                    lp.leftMargin = (dragLeft + event.rawX - dragRawX).toInt().coerceIn(0, maxLeft)
                    lp.topMargin = (dragTop + event.rawY - dragRawY).toInt().coerceIn(0, maxTop)
                    view.layoutParams = lp
                }
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (pinchActive) {
                    persistPinchSize(key, view)
                    pinchActive = false
                    val remaining = if (event.actionIndex == 0) 1 else 0
                    if (remaining < event.pointerCount) {
                        dragRawX = event.rawX + (event.getX(remaining) - event.getX(0))
                        dragRawY = event.rawY + (event.getY(remaining) - event.getY(0))
                        dragLeft = lp.leftMargin
                        dragTop = lp.topMargin
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (pinchActive) persistPinchSize(key, view)
                pinchActive = false
                view.alpha = buttonOpacity / 100f
                savePosition(key, lp.leftMargin, lp.topMargin)
                return true
            }
        }
        return true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        // Update child dimensions first. On the first layout, view.width/height
        // can still be zero here, so restore coordinates only after layout.
        applyButtonStyle()
        post {
            if (width <= 0 || height <= 0) return@post
            controls.forEach { (key, view) ->
                val lp = view.layoutParams as LayoutParams
                val prefix = if (layoutMode == "ps") "ps_" else ""
                val savedX = prefs.getFloat("${prefix}x_$key", Float.NaN)
                val savedY = prefs.getFloat("${prefix}y_$key", Float.NaN)
                val defaults = if (layoutMode == "ps") psDefaultPositions else defaultPositions
                val default = defaults[key] ?: (0.5f to 0.5f)
                val fx = if (savedX.isNaN()) default.first else savedX.coerceIn(0f, 1f)
                val fy = if (savedY.isNaN()) default.second else savedY.coerceIn(0f, 1f)
                val maxLeft = max(0, width - view.width)
                val maxTop = max(0, height - view.height)
                lp.leftMargin = (fx * maxLeft).toInt().coerceIn(0, maxLeft)
                lp.topMargin = (fy * maxTop).toInt().coerceIn(0, maxTop)
                view.layoutParams = lp
            }
            applyAspectRatio()
        }
    }

    private fun savePosition(key: String, left: Int, top: Int) {
        if (width <= 0 || height <= 0) return
        val view = controls[key] ?: return
        val maxLeft = max(0, width - view.width)
        val maxTop = max(0, height - view.height)
        val normalizedX = if (maxLeft == 0) 0f else (left.toFloat() / maxLeft).coerceIn(0f, 1f)
        val normalizedY = if (maxTop == 0) 0f else (top.toFloat() / maxTop).coerceIn(0f, 1f)
        val prefix = if (layoutMode == "ps") "ps_" else ""
        prefs.edit()
            .putFloat("${prefix}x_$key", normalizedX)
            .putFloat("${prefix}y_$key", normalizedY)
            .apply()
    }

    private fun applyButtonStyle() {
        controls.forEach { (key, view) ->
            val defaultSize = (view.tag as? Int) ?: buttonSize
            val base = prefs.getInt("size_$key", defaultSize).coerceIn(30, 100)
            val isCompact = (view.text?.length ?: 0) > 1 && (view.text == "SELECT" || view.text == "START")
            val layoutScale = if (layoutMode == "ps") 1.16f else 1f
            val size = (base * buttonSize / 54f * layoutScale).toInt().coerceIn(48, 100)
            view.layoutParams = (view.layoutParams as LayoutParams).apply {
                width = dp(size)
                height = dp(if (isCompact) (size * 0.88f).toInt().coerceAtLeast(48) else size)
            }
            view.alpha = buttonOpacity / 100f
        }
    }

    private fun applyAspectRatio() {
        val host = parent as? FrameLayout ?: return
        if (host.width <= 0 || host.height <= 0 || host.childCount == 0) return
        val surface = (0 until host.childCount).map { host.getChildAt(it) }
            .firstOrNull { it.javaClass.simpleName == "SurfaceView" } ?: return
        val ratio = prefs.getString("aspect_ratio", "16:9") ?: "16:9"
        val w = host.width
        val h = host.height
        val target = when (ratio) {
            "16:9" -> 16f / 9f
            "Stretch" -> 0f
            else -> 4f / 3f
        }
        val lp = surface.layoutParams as LayoutParams
        if (target == 0f) {
            lp.width = w
            lp.height = h
        } else if (w.toFloat() / h > target) {
            lp.width = (h * target).toInt()
            lp.height = h
        } else {
            lp.width = w
            lp.height = (w / target).toInt()
        }
        lp.gravity = Gravity.CENTER
        surface.layoutParams = lp

        // Keep the touch overlay inside the actual game viewport, not the
        // entire phone display. This prevents bottom/side controls from
        // drifting into the black letterbox area at 4:3 or 16:9.
        val overlayParams = this.layoutParams as? FrameLayout.LayoutParams
        if (overlayParams != null) {
            overlayParams.width = lp.width
            overlayParams.height = lp.height
            overlayParams.gravity = Gravity.CENTER
            this.layoutParams = overlayParams
        }
    }

    fun showControlSettings() {
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        val visibilityGroup = RadioGroup(context).apply { orientation = RadioGroup.VERTICAL }
        val visibilityOptions = listOf("Auto", "Always On", "Always Off")
        val visibilityValues = listOf("auto", "on", "off")
        visibilityOptions.forEachIndexed { index, label ->
            val radio = RadioButton(context).apply {
                text = label
                id = View.generateViewId()
                isChecked = (prefs.getString("visibility", "auto") ?: "auto") == visibilityValues[index]
            }
            visibilityGroup.addView(radio)
            radio.tag = visibilityValues[index]
        }
        panel.addView(TextView(context).apply { text = "Touch controls visibility"; setTextColor(Color.WHITE); textSize = 14f })
        panel.addView(visibilityGroup)

        panel.addView(TextView(context).apply {
            text = "Button size"
            setTextColor(Color.WHITE)
            textSize = 14f
        })
        val sizeSeek = SeekBar(context).apply {
            max = 44
            progress = buttonSize - 38
        }
        panel.addView(sizeSeek)

        panel.addView(TextView(context).apply {
            text = "Button opacity"
            setTextColor(Color.WHITE)
            textSize = 14f
        })
        val opacitySeek = SeekBar(context).apply {
            max = 75
            progress = buttonOpacity - 25
        }
        panel.addView(opacitySeek)

        panel.addView(TextView(context).apply {
            text = "Game aspect ratio"
            setTextColor(Color.WHITE)
            textSize = 14f
        })
        val ratioGroup = RadioGroup(context).apply { orientation = RadioGroup.VERTICAL }
        listOf("4:3", "16:9", "Stretch").forEach { ratio ->
            val radio = RadioButton(context).apply {
                text = ratio
                id = View.generateViewId()
                isChecked = (prefs.getString("aspect_ratio", "16:9") ?: "16:9") == ratio
            }
            ratioGroup.addView(radio)
        }
        panel.addView(ratioGroup)

        panel.addView(TextView(context).apply {
            text = "Resize an individual button"
            setTextColor(Color.WHITE)
            textSize = 14f
        })
        val buttonPicker = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, controls.keys.toList())
            setSelection(controls.keys.indexOf(prefs.getString("selected_size_key", "X")).coerceAtLeast(0))
        }
        panel.addView(buttonPicker)
        val individualSizeSeek = SeekBar(context).apply {
            max = 70
            progress = (prefs.getInt("size_X", 58) - 30).coerceIn(0, 70)
        }
        panel.addView(individualSizeSeek)
        var selectedSizeKey = controls.keys.firstOrNull() ?: "X"
        fun loadIndividualSize(key: String) {
            selectedSizeKey = key
            val defaultSize = (controls[key]?.tag as? Int) ?: 54
            individualSizeSeek.progress = (prefs.getInt("size_$key", defaultSize) - 30).coerceIn(0, 70)
        }
        var hasLoadedSizeSelection = false
        buttonPicker.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val key = controls.keys.elementAtOrNull(position) ?: return
                // Save the previous button before switching the picker, so several
                // buttons can be resized in one settings session.
                if (hasLoadedSizeSelection) {
                    prefs.edit()
                        .putInt("size_$selectedSizeKey", individualSizeSeek.progress + 30)
                        .apply()
                }
                loadIndividualSize(key)
                hasLoadedSizeSelection = true
            }
        }
        loadIndividualSize(controls.keys.elementAtOrNull(buttonPicker.selectedItemPosition) ?: selectedSizeKey)
        hasLoadedSizeSelection = true

        val settingsScroll = ScrollView(context).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(panel)
        }
        val dialog = AlertDialog.Builder(context)
            .setTitle(if (editMode) "Touch layout editor" else "Gameplay settings")
            .setView(settingsScroll)
            .setPositiveButton(if (editMode) "Finish editing" else "Save settings", null)
            .setNeutralButton(if (editMode) "Keep editing" else "Edit layout") { _, _ ->
                if (!editMode) {
                    editMode = true
                    controls.values.forEach { it.alpha = 1f; it.isSelected = true }
                }
            }
            .setNegativeButton("Reset layout") { _, _ ->
                val prefix = if (layoutMode == "ps") "ps_" else ""
                val defaults = if (layoutMode == "ps") psDefaultPositions else defaultPositions
                defaults.keys.forEach { key ->
                    prefs.edit().remove("${prefix}x_$key").remove("${prefix}y_$key").apply()
                }
                controls.keys.forEach { key ->
                    val default = defaults[key] ?: return@forEach
                    val view = controls[key] ?: return@forEach
                    val lp = view.layoutParams as LayoutParams
                    lp.leftMargin = (default.first * max(0, width - view.width)).toInt()
                    lp.topMargin = (default.second * max(0, height - view.height)).toInt()
                    view.layoutParams = lp
                }
            }
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val selectedVisibility = visibilityGroup.checkedRadioButtonId
                    .let { id -> visibilityGroup.findViewById<RadioButton>(id)?.tag as? String }
                    ?: "auto"
                buttonSize = (sizeSeek.progress + 38).coerceIn(38, 82)
                buttonOpacity = (opacitySeek.progress + 25).coerceIn(25, 100)
                val checkedRatio = ratioGroup.checkedRadioButtonId
                    .let { id -> ratioGroup.findViewById<RadioButton>(id)?.text?.toString() } ?: "4:3"
                prefs.edit()
                    .putString("visibility", selectedVisibility)
                    .putInt("button_size", buttonSize)
                    .putInt("button_opacity", buttonOpacity)
                    .putString("aspect_ratio", checkedRatio)
                    .putString("selected_size_key", selectedSizeKey)
                    .putInt("size_$selectedSizeKey", individualSizeSeek.progress + 30)
                    .apply()
                if (editMode) {
                    editMode = false
                    controls.values.forEach { it.isSelected = false }
                }
                applyButtonStyle()
                applyAspectRatio()
                refreshVisibility()
                dialog.dismiss()
            }
        }
        dialog.show()
        // In landscape the content can exceed the available height. Give the
        // ScrollView a bounded viewport so the lower controls remain reachable.
        val screenWidth = resources.displayMetrics.widthPixels
        val screenHeight = resources.displayMetrics.heightPixels
        dialog.window?.setLayout(
            (screenWidth * 0.92f).toInt().coerceAtLeast(dp(280)),
            (screenHeight * 0.78f).toInt().coerceAtLeast(dp(220))
        )
    }

    private fun toggleLayout() {
        layoutMode = if (layoutMode == "ps") "new" else "ps"
        prefs.edit().putString("layout_mode", layoutMode).apply()
        applyButtonStyle()
        refreshVisibility()
        post {
            if (width <= 0 || height <= 0) return@post
            val prefix = if (layoutMode == "ps") "ps_" else ""
            val defaults = if (layoutMode == "ps") psDefaultPositions else defaultPositions
            controls.forEach { (key, view) ->
                val lp = view.layoutParams as LayoutParams
                val savedX = prefs.getFloat("${prefix}x_$key", Float.NaN)
                val savedY = prefs.getFloat("${prefix}y_$key", Float.NaN)
                val default = defaults[key] ?: (0.5f to 0.5f)
                val fx = if (savedX.isNaN()) default.first else savedX.coerceIn(0f, 1f)
                val fy = if (savedY.isNaN()) default.second else savedY.coerceIn(0f, 1f)
                val maxLeft = max(0, width - view.width)
                val maxTop = max(0, height - view.height)
                lp.leftMargin = (fx * maxLeft).toInt().coerceIn(0, maxLeft)
                lp.topMargin = (fy * maxTop).toInt().coerceIn(0, maxTop)
                view.layoutParams = lp
            }
        }
    }

    fun refreshVisibility() {
        // Keep the settings handle available even when touch controls are hidden.
        visibility = View.VISIBLE
        val mode = prefs.getString("visibility", "auto") ?: "auto"
        val showButtons = when (mode) {
            "on" -> true
            "off" -> false
            else -> !hasPhysicalGamepad()
        }
        controls.forEach { (key, view) ->
            val belongsToLayout = layoutMode == "ps" || key !in setOf("DOWN", "A", "X")
            view.visibility = if (showButtons && belongsToLayout) View.VISIBLE else View.GONE
        }
        controls["LAYOUT"]?.contentDescription = if (layoutMode == "ps") {
            "Switch to new racing touch layout"
        } else {
            "Switch to classic PlayStation touch layout"
        }
        val deviceDescriptions = StringBuilder()
        for (deviceId: Int in InputDevice.getDeviceIds()) {
            val device: InputDevice? = InputDevice.getDevice(deviceId)
            if (device != null) {
                if (deviceDescriptions.isNotEmpty()) deviceDescriptions.append(", ")
                deviceDescriptions.append(device.name)
                    .append("[virtual=").append(device.isVirtual)
                    .append(",sources=0x").append(device.sources.toString(16)).append("]")
            }
        }
        android.util.Log.i(
            "NASCAR-RUMBLE",
            "Touch overlay visibility=$mode show=$showButtons devices=$deviceDescriptions"
        )
    }

    private fun hasPhysicalGamepad(): Boolean =
        InputDevice.getDeviceIds().any { id ->
            val device = InputDevice.getDevice(id) ?: return@any false
            // Auto must react to a real external controller, not an internal,
            // virtual or system input device that happens to expose joystick axes.
            // InputDevice.isExternal() was added in API 29. On API 26–28,
            // non-virtual devices exposing gamepad/joystick sources are treated
            // as external so Auto detection cannot crash older supported devices.
            val external = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                device.isExternal
            } else {
                true
            }
            if (device.isVirtual || !external) return@any false
            val gamepad = device.supportsSource(InputDevice.SOURCE_GAMEPAD)
            val joystick = device.supportsSource(InputDevice.SOURCE_JOYSTICK)
            val detected = gamepad || joystick
            android.util.Log.d(
                "NASCAR-RUMBLE",
                "Auto gamepad probe name=${device.name} id=${device.id} external=${device.isExternal} " +
                    "virtual=${device.isVirtual} gamepad=$gamepad joystick=$joystick detected=$detected"
            )
            detected
        }

    override fun onInputDeviceAdded(deviceId: Int) = refreshVisibility()
    override fun onInputDeviceRemoved(deviceId: Int) = refreshVisibility()
    override fun onInputDeviceChanged(deviceId: Int) = refreshVisibility()

    fun cancelActivePresses() {
        activePointers.keys.toList().forEach { key ->
            activePointers.remove(key)
            onControl(key, false)
            controls[key]?.alpha = buttonOpacity / 100f
        }
    }

    fun release() {
        inputManager.unregisterInputDeviceListener(this)
        cancelActivePresses()
        listOf("UP", "DOWN", "LEFT", "RIGHT", "A", "B", "X", "Y", "START", "SELECT", "L1", "L2", "R1", "R2")
            .forEach { onControl(it, false) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
