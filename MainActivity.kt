
package com.trz.tracker

import android.app.Activity
import android.app.AlertDialog
import android.animation.ValueAnimator
import android.animation.ObjectAnimator
import android.view.animation.LinearInterpolator
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.Editable
import android.text.TextWatcher
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity() {

    private val prefs by lazy {
        getSharedPreferences("trz_records", MODE_PRIVATE)
    }

    private val screenBg = Color.rgb(8, 9, 12)
    private val panel = Color.rgb(22, 24, 29)
    private val tile = Color.rgb(39, 43, 50)
    private val red = Color.rgb(242, 20, 42)
    private val white = Color.rgb(246, 247, 249)
    private val silver = Color.rgb(190, 195, 203)
    private val muted = Color.rgb(139, 145, 155)
    private val edge = Color.rgb(65, 70, 79)

    private lateinit var root: LinearLayout
    private lateinit var carName: EditText
    private lateinit var speed: EditText
    private lateinit var voltage: EditText
    private lateinit var duration: EditText
    private lateinit var note: EditText
    private lateinit var history: LinearLayout
    private lateinit var bestSpeed: TextView
    private lateinit var totalRuns: TextView
    private lateinit var trackerScreen: LinearLayout
    private lateinit var timerScreen: LinearLayout
    private lateinit var trackerTab: Button
    private lateinit var timerTab: Button
    private lateinit var timerDisplay: TextView
    private lateinit var lapHistory: LinearLayout
    private lateinit var speedGauge: SpeedGaugeView
    private lateinit var raceTrackView: Mini4wdTrackView
    private lateinit var splashStreaks: RacingStreakView
    private var timerPulse: ObjectAnimator? = null
    private var timerRunning = false
    private var timerStartedAt = 0L
    private var elapsedBeforeStart = 0L
    private var lastLapElapsed = 0L
    private val lapTimes = mutableListOf<Long>()
    private val timerHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val timerTick = object : Runnable {
        override fun run() {
            if (timerRunning) {
                timerDisplay.text = formatTime(currentElapsed())
                timerHandler.postDelayed(this, 30L)
            }
        }
    }

    private fun records(): JSONArray {
        return try {
            JSONArray(prefs.getString("items", "[]"))
        } catch (e: Exception) {
            JSONArray()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep content below the phone status bar.
        window.statusBarColor = Color.rgb(8, 9, 12)
        window.navigationBarColor = Color.rgb(8, 9, 12)

        if (android.os.Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(true)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = 0
            window.clearFlags(
                android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
            )
        }

        showBootSplash()
    }

    private fun showBootSplash() {
        @Suppress("DEPRECATION")
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN,
            android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
        )

        val splashRoot = android.widget.FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        val wallpaper = ImageView(this).apply {
            try {
                setImageDrawable(
                    assets.open("trz.boot.png").use {
                        android.graphics.drawable.Drawable.createFromStream(it, null)
                    }
                )
            } catch (e: Exception) {
                setBackgroundColor(Color.BLACK)
            }
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0f
            contentDescription = "TRZ Tracker startup screen"
        }

        splashRoot.addView(
            wallpaper,
            android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )

        // Animated diagonal racing light streaks over the startup artwork.
        splashStreaks = RacingStreakView(this).apply { alpha = 0.78f }
        splashRoot.addView(
            splashStreaks,
            android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        splashStreaks.start()

        val loading = TextView(this).apply {
            text = "INITIALIZING TRZ TRACKER..."
            textSize = 11f
            letterSpacing = 0.18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setShadowLayer(dp(5).toFloat(), 0f, 0f, Color.BLACK)
        }

        val progress = ProgressBar(
            this, null, android.R.attr.progressBarStyleHorizontal
        ).apply {
            isIndeterminate = true
            progressTintList = android.content.res.ColorStateList.valueOf(red)
        }

        val bottomPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(8), dp(28), dp(24))
            addView(loading, matchWrap())
            addView(progress, LinearLayout.LayoutParams(
                dp(190), dp(4)
            ).apply { topMargin = dp(12) })
        }

        splashRoot.addView(
            bottomPanel,
            android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )

        setContentView(splashRoot)

        wallpaper.animate()
            .alpha(1f)
            .scaleX(1.025f)
            .scaleY(1.025f)
            .setDuration(900)
            .start()

        android.os.Handler(mainLooper).postDelayed({
            @Suppress("DEPRECATION")
            splashStreaks.stop()
            window.clearFlags(
                android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
            )
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                window.setDecorFitsSystemWindows(true)
            }
            buildScreen()
            renderHistory()
            animateTrackerEntrance()
        }, 2500L)
    }

    private fun animateTrackerEntrance() {
        val content = findViewById<ViewGroup>(android.R.id.content)
            ?.getChildAt(0) ?: return
        content.alpha = 0f
        content.translationY = dp(24).toFloat()
        content.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(550L)
            .start()
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun rounded(color: Int, radius: Int) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun outline(color: Int, radius: Int) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(2), Color.rgb(125, 128, 133))
        }

    // Layered graphite gradient used for the carbon-fiber racing surfaces.
    // This is drawn natively, so no extra image asset is required.
    private fun carbonPanel(radius: Int, accent: Boolean = false): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (accent) {
                intArrayOf(
                    Color.rgb(48, 25, 30),
                    Color.rgb(25, 19, 23),
                    Color.rgb(15, 16, 20)
                )
            } else {
                intArrayOf(
                    Color.rgb(40, 43, 49),
                    Color.rgb(24, 27, 32),
                    Color.rgb(13, 15, 19)
                )
            }
        ).apply {
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(1), if (accent) red else Color.rgb(76, 82, 92))
        }
    }

    private fun carbonButton(color: Int, radius: Int = 13): GradientDrawable {
        val colors = if (color == red) {
            intArrayOf(Color.rgb(255, 54, 72), Color.rgb(190, 8, 29), Color.rgb(112, 5, 20))
        } else {
            intArrayOf(Color.rgb(91, 98, 108), Color.rgb(48, 53, 61), Color.rgb(25, 28, 34))
        }
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply {
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(1), if (color == red) Color.rgb(255, 90, 105) else Color.rgb(105, 112, 122))
        }
    }

    private fun matchWrap() =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

    private fun weighted() =
        LinearLayout.LayoutParams(0, dp(142), 1f)

    private fun weightedSmall() =
        LinearLayout.LayoutParams(0, -2, 1f)

    private fun buildScreen() {

        // Main vertical layout
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = carbonPanel(0)
            setPadding(dp(14), dp(8), dp(14), dp(20))
        }

        // ScrollView keeps the screen usable on smaller phones.
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            isVerticalScrollBarEnabled = false
            addView(root)
        }

        setContentView(scroll)

        // LARGE TRZ BANNER
        val banner = ImageView(this).apply {
            try {
                setImageDrawable(
                    assets.open("trz.banner.png").use {
                        android.graphics.drawable.Drawable.createFromStream(
                            it, null
                        )
                    }
                )
            } catch (e: Exception) {
                setBackgroundColor(Color.BLACK)
            }

            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            contentDescription = "TRZ Tracker Banner"
        }

        root.addView(
            banner,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(176)
            ).apply {
                bottomMargin = dp(2)
            }
        )

        val brandLine = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(3), dp(2), dp(3), dp(12))
        }
        val brandAccent = View(this).apply {
            setBackgroundColor(red)
        }
        brandLine.addView(brandAccent, LinearLayout.LayoutParams(dp(4), dp(17)))
        brandLine.addView(
            text("  TAMIYA RACING ZONE  /  PERFORMANCE LOG", 10, silver, true).apply {
                letterSpacing = 0.13f
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        brandLine.addView(text("TRZ // CARBON", 10, red, true))
        root.addView(brandLine, matchWrap())

        // TRACKER / TIMER TABS
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = carbonPanel(15)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        trackerTab = actionButton("TRACKER", red, white) { showTab(true) }
        timerTab = actionButton("TIMER", tile, white) { showTab(false) }
        tabs.addView(trackerTab, LinearLayout.LayoutParams(0, dp(48), 1f))
        tabs.addView(spaceWidth(6))
        tabs.addView(timerTab, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(tabs, matchWrap().apply { bottomMargin = dp(10) })

        trackerScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(trackerScreen, matchWrap())

        // LIVE animated speed dashboard, driven by the speed field and saved runs.
        speedGauge = SpeedGaugeView(this)
        trackerScreen.addView(speedGauge, matchWrap().apply {
            bottomMargin = dp(8)
        })

        // Always-visible animated Mini 4WD track inside the Tracker UI.
        raceTrackView = Mini4wdTrackView(this)
        trackerScreen.addView(raceTrackView, matchWrap().apply {
            bottomMargin = dp(12)
        })
        raceTrackView.start()

        // FORM CARD
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = carbonPanel(28)
        }

        trackerScreen.addView(card, matchWrap())

        // CAR NAME
        carName = editField("CAR NAME (e.g. DASH-1)", false)

        card.addView(
            carName,
            matchWrap().apply {
                height = dp(54)
                bottomMargin = dp(12)
            }
        )

        // SPEED / VOLTAGE / TIME
        val metrics = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        metrics.addView(metricCard("SPEED", "km/h") {
            speed = it
        }, weighted())

        metrics.addView(spaceWidth(7))

        metrics.addView(metricCard("VOLTAGE", "Volts") {
            voltage = it
        }, weighted())

        metrics.addView(spaceWidth(7))

        metrics.addView(metricCard("TIME", "Seconds") {
            duration = it
        }, weighted())

        card.addView(metrics)

        speed.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                speedGauge.animateTo(s?.toString()?.toFloatOrNull() ?: 0f)
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // OPTIONAL NOTE
        note = editField("NOTE / DESCRIPTION (optional)", false)

        card.addView(
            note,
            matchWrap().apply {
                height = dp(54)
                topMargin = dp(12)
            }
        )

        // SAVE BUTTON
        val save = actionButton("SAVE RUN", red, white) {
            saveRun()
        }

        card.addView(
            save,
            matchWrap().apply {
                topMargin = dp(14)
                height = dp(58)
            }
        )

        // CLEAR BUTTON
        val clear = actionButton(
            "  CLEAR RECORDS",
            Color.rgb(58, 61, 66),
            white
        ) {
            confirmClear()
        }

        card.addView(
            clear,
            matchWrap().apply {
                topMargin = dp(8)
                height = dp(54)
            }
        )

        // STATISTICS
        val stats = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(2))
        }

        bestSpeed = text("BEST SPEED: -- km/h", 12, muted, true)
        totalRuns = text("RUNS: 0", 12, muted, true)

        stats.addView(
            bestSpeed,
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        stats.addView(
            totalRuns,
            LinearLayout.LayoutParams(0, -2, 1f).apply {
                gravity = Gravity.END
            }
        )

        card.addView(stats)

        // HISTORY TITLE
        trackerScreen.addView(
            text(
                "RUN HISTORY   •   BEST SPEED   •   PREVIOUS RECORDS",
                13,
                silver,
                true
            ).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(18), 0, dp(12))
            }
        )

        history = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        trackerScreen.addView(history, matchWrap())

        trackerScreen.addView(
            text(
                "LOCAL DATA  •  YOUR RECORDS STAY ON THIS DEVICE",
                9,
                muted,
                false
            ).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(18), 0, 0)
            }
        )

        buildTimerScreen()
        showTab(true)
    }

    private fun buildTimerScreen() {
        timerScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(14), dp(22), dp(14), dp(20))
            background = carbonPanel(20)
            visibility = View.GONE
        }

        timerDisplay = text("00:00.000", 40, red, true).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            letterSpacing = 0.04f
            setShadowLayer(dp(12).toFloat(), 0f, 0f, Color.argb(95, 242, 20, 42))
            setPadding(0, dp(24), 0, dp(28))
        }
        timerScreen.addView(timerDisplay, matchWrap())

        val topButtons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        topButtons.addView(actionButton("START", red, white) { startTimer() },
            LinearLayout.LayoutParams(0, dp(58), 1f))
        topButtons.addView(spaceWidth(8))
        topButtons.addView(actionButton("LAP", tile, white) { recordLap() },
            LinearLayout.LayoutParams(0, dp(58), 1f))
        timerScreen.addView(topButtons, matchWrap())

        val bottomButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        bottomButtons.addView(actionButton("STOP", Color.rgb(58, 61, 66), white) { stopTimer() },
            LinearLayout.LayoutParams(0, dp(54), 1f))
        bottomButtons.addView(spaceWidth(8))
        bottomButtons.addView(actionButton("RESET", Color.rgb(58, 61, 66), white) { resetTimer() },
            LinearLayout.LayoutParams(0, dp(54), 1f))
        timerScreen.addView(bottomButtons, matchWrap())

        timerScreen.addView(text("LAP HISTORY  •  BEST LAP", 13, muted, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(26), 0, dp(12))
        })
        lapHistory = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        timerScreen.addView(lapHistory, matchWrap())
        root.addView(timerScreen, matchWrap())
        renderLapHistory()
    }

    private fun showTab(showTracker: Boolean) {
        val incoming = if (showTracker) trackerScreen else timerScreen
        val outgoing = if (showTracker) timerScreen else trackerScreen
        outgoing.animate().cancel()
        incoming.animate().cancel()
        outgoing.visibility = View.GONE
        incoming.visibility = View.VISIBLE
        incoming.alpha = 0f
        incoming.translationX = if (showTracker) -dp(14).toFloat() else dp(14).toFloat()
        incoming.animate().alpha(1f).translationX(0f).setDuration(240L)
            .setInterpolator(android.view.animation.DecelerateInterpolator()).start()
        trackerTab.background = carbonButton(if (showTracker) red else tile, 12)
        timerTab.background = carbonButton(if (showTracker) tile else red, 12)
    }

    private fun currentElapsed(): Long =
        elapsedBeforeStart + if (timerRunning)
            android.os.SystemClock.elapsedRealtime() - timerStartedAt else 0L

    private fun startTimer() {
        if (timerRunning) return
        timerStartedAt = android.os.SystemClock.elapsedRealtime()
        timerRunning = true
        timerPulse?.cancel()
        timerPulse = ObjectAnimator.ofFloat(timerDisplay, View.SCALE_X, 1f, 1.035f, 1f).apply {
            duration = 850L
            repeatCount = ValueAnimator.INFINITE
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
            start()
        }
        timerDisplay.animate().scaleY(1.035f).setDuration(850L).withEndAction {
            timerDisplay.animate().scaleY(1f).setDuration(850L).start()
        }.start()
        timerHandler.removeCallbacks(timerTick)
        timerHandler.post(timerTick)
    }

    private fun stopTimer() {
        if (!timerRunning) return
        elapsedBeforeStart = currentElapsed()
        timerRunning = false
        timerPulse?.cancel()
        timerDisplay.animate().scaleX(1f).scaleY(1f).setDuration(160L).start()
        timerHandler.removeCallbacks(timerTick)
        timerDisplay.text = formatTime(elapsedBeforeStart)
    }

    private fun resetTimer() {
        timerRunning = false
        timerPulse?.cancel()
        timerDisplay.animate().scaleX(1f).scaleY(1f).setDuration(160L).start()
        timerHandler.removeCallbacks(timerTick)
        elapsedBeforeStart = 0L
        timerStartedAt = 0L
        lastLapElapsed = 0L
        lapTimes.clear()
        timerDisplay.text = "00:00.000"
        renderLapHistory()
    }

    private fun recordLap() {
        val elapsed = currentElapsed()
        if (elapsed <= 0L) {
            Toast.makeText(this, "Start the timer first.", Toast.LENGTH_SHORT).show()
            return
        }
        lapTimes.add(elapsed - lastLapElapsed)
        lastLapElapsed = elapsed
        renderLapHistory()
    }

    private fun renderLapHistory() {
        if (!::lapHistory.isInitialized) return
        lapHistory.removeAllViews()
        if (lapTimes.isEmpty()) {
            lapHistory.addView(text("No laps recorded yet.", 13, muted, false).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(12), 0, dp(12))
            })
            return
        }
        val best = lapTimes.minOrNull() ?: 0L
        lapTimes.forEachIndexed { index, lap ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(12), dp(12), dp(12))
                background = carbonPanel(11)
            }
            row.addView(text("LAP ${index + 1}", 14, white, true),
                LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(text(formatTime(lap) + if (lap == best) "  BEST" else "",
                14, if (lap == best) red else white, true))
            lapHistory.addView(row, matchWrap().apply { bottomMargin = dp(7) })
        }
    }

    private fun formatTime(ms: Long): String {
        val minutes = ms / 60000
        val seconds = (ms % 60000) / 1000
        val millis = ms % 1000
        return String.format(Locale.US, "%02d:%02d.%03d", minutes, seconds, millis)
    }

    private fun editField(
        hintText: String,
        numeric: Boolean
    ): EditText {

        return EditText(this).apply {
            hint = hintText
            textSize = 16f
            gravity = Gravity.CENTER_VERTICAL

            setTextColor(white)
            setHintTextColor(muted)
            setSingleLine(true)

            inputType = if (numeric) {
                android.text.InputType.TYPE_CLASS_NUMBER or
                    android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
            } else {
                android.text.InputType.TYPE_CLASS_TEXT or
                    android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }

            background = carbonPanel(11)
            setPadding(dp(14), 0, dp(14), 0)
        }
    }

    private fun metricCard(
        label: String,
        unit: String,
        onInput: (EditText) -> Unit
    ): LinearLayout {

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(12), dp(8), dp(10))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(49, 52, 57), Color.rgb(35, 38, 43))).apply { cornerRadius = dp(24).toFloat() }
        }

        box.addView(
            text(label, 16, white, true).apply {
                gravity = Gravity.CENTER
                letterSpacing = 0.10f
            }
        )

        val input = editField("", true).apply {
            textSize = 23f
            typeface = Typeface.MONOSPACE
            gravity = Gravity.CENTER
            background = outline(Color.rgb(35, 38, 43), 14)
            setPadding(dp(3), 0, dp(3), 0)
        }

        onInput(input)

        box.addView(
            input,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(50)
            ).apply {
                topMargin = dp(10)
                bottomMargin = dp(6)
            }
        )

        box.addView(
            text(unit, 14, silver, false).apply {
                gravity = Gravity.CENTER
            }
        )

        return box
    }

    private fun actionButton(
        label: String,
        color: Int,
        textColor: Int,
        action: () -> Unit
    ): Button {

        return Button(this).apply {
            text = label
            textSize = when (label.trim()) {
                "SAVE RUN" -> 20f
                "CLEAR RECORDS" -> 18f
                else -> 14f
            }
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            setTextColor(textColor)
            isAllCaps = true
            letterSpacing = 0.07f
            background = when (label.trim()) {
                "SAVE RUN" -> GradientDrawable().apply {
                    setColor(Color.rgb(245, 0, 28))
                    cornerRadius = dp(18).toFloat()
                }
                "CLEAR RECORDS" -> GradientDrawable().apply {
                    setColor(Color.rgb(61, 64, 69))
                    cornerRadius = dp(18).toFloat()
                }
                else -> carbonButton(color, 13)
            }
            elevation = dp(2).toFloat()
            stateListAnimator = null
            setOnClickListener {
                animate().scaleX(0.97f).scaleY(0.97f).setDuration(65L)
                    .withEndAction {
                        animate().scaleX(1f).scaleY(1f).setDuration(90L).start()
                        action()
                    }.start()
            }
        }
    }

    private fun saveRun() {

        val name = carName.text.toString().trim()

        val s = speed.text.toString().toDoubleOrNull()
        val v = voltage.text.toString().toDoubleOrNull()
        val t = duration.text.toString().toDoubleOrNull()

        if (name.isBlank()) {
            carName.error = "Enter car name"
            return
        }

        // Speed, voltage and time are optional individually.
        // At least one measurement must be entered.
        if (s == null && v == null && t == null) {
            Toast.makeText(
                this,
                "Enter at least one measurement.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        if ((s != null && s < 0) ||
            (v != null && v < 0) ||
            (t != null && t < 0)
        ) {
            Toast.makeText(
                this,
                "Measurements cannot be negative.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val data = records()

        data.put(JSONObject().apply {
            put("car", name)
            put("speed", s ?: JSONObject.NULL)
            put("voltage", v ?: JSONObject.NULL)
            put("time", t ?: JSONObject.NULL)
            put("note", note.text.toString().trim())
        })

        prefs.edit()
            .putString("items", data.toString())
            .apply()

        carName.text.clear()
        speed.text.clear()
        voltage.text.clear()
        duration.text.clear()
        note.text.clear()

        speedGauge.animateTo(s ?: 0f)
        renderHistory()
        val savedCard = history.getChildAt(0)
        savedCard?.alpha = 0f
        savedCard?.translationY = dp(18).toFloat()
        savedCard?.animate()?.alpha(1f)?.translationY(0f)?.setDuration(360L)?.start()

        Toast.makeText(
            this,
            "Run saved!",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun confirmClear() {

        if (records().length() == 0) {
            Toast.makeText(
                this,
                "No records to clear.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Clear all records?")
            .setMessage(
                "This will permanently delete every saved run on this phone."
            )
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("CLEAR") { _, _ ->
                prefs.edit().remove("items").apply()
                renderHistory()

                Toast.makeText(
                    this,
                    "All records cleared.",
                    Toast.LENGTH_SHORT
                ).show()
            }
            .show()
    }

    private fun renderHistory() {

        if (!::history.isInitialized) return

        history.removeAllViews()

        val data = records()
        var best = 0.0
        var hasSpeed = false

        for (i in 0 until data.length()) {
            val r = data.getJSONObject(i)

            if (!r.isNull("speed")) {
                val value = r.optDouble("speed")
                best = maxOf(best, value)
                hasSpeed = true
            }
        }

        bestSpeed.text =
            "BEST SPEED: ${
                if (hasSpeed)
                    String.format(Locale.getDefault(), "%.1f", best)
                else "--"
            } km/h"

        totalRuns.text = "RUNS: ${data.length()}"
        speedGauge.animateTo(if (hasSpeed) best.toFloat() else 0f)

        if (data.length() == 0) {
            history.addView(
                text("No runs recorded yet.", 13, muted, false).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, dp(18), 0, dp(18))
                }
            )
            return
        }

        for (i in data.length() - 1 downTo 0) {

            val r = data.getJSONObject(i)

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(16), dp(18), dp(16))
                background = carbonPanel(22)
            }

            val recordTop = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            recordTop.addView(View(this).apply {
                setBackgroundColor(red)
            }, LinearLayout.LayoutParams(dp(3), dp(22)))
            recordTop.addView(
                text("  " + r.optString("car").uppercase(Locale.getDefault()), 20, red, true),
                LinearLayout.LayoutParams(0, -2, 1f)
            )
            recordTop.addView(text("SAVED RUN", 9, muted, true))
            row.addView(recordTop)

            val values = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(5), 0, 0)
            }

            val speedText = if (r.isNull("speed")) {
                "-- km/h"
            } else {
                String.format(
                    Locale.getDefault(),
                    "%.1f km/h",
                    r.optDouble("speed")
                )
            }

            val voltageText = if (r.isNull("voltage")) {
                "-- V"
            } else {
                String.format(
                    Locale.getDefault(),
                    "%.2f V",
                    r.optDouble("voltage")
                )
            }

            val timeText = if (r.isNull("time")) {
                "-- sec"
            } else {
                String.format(
                    Locale.getDefault(),
                    "%.1f sec",
                    r.optDouble("time")
                )
            }

            values.addView(
                text(speedText, 18, white, true),
                weightedSmall()
            )

            values.addView(
                text(voltageText, 18, white, true),
                weightedSmall()
            )

            values.addView(
                text(timeText, 18, white, true),
                weightedSmall()
            )

            row.addView(values)

            val savedNote = r.optString("note")

            if (savedNote.isNotBlank()) {
                row.addView(
                    text(savedNote, 12, muted, false).apply {
                        setPadding(0, dp(8), 0, 0)
                    }
                )
            }

            history.addView(
                row,
                matchWrap().apply {
                    bottomMargin = dp(8)
                }
            )
        }
    }

    // Always-visible miniature racing lane with a continuously moving Mini 4WD car.
    private inner class Mini4wdTrackView(context: android.content.Context) : View(context) {
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(18, 20, 25) }
        private val lane = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(77, 82, 91); style = Paint.Style.STROKE; strokeWidth = dp(3).toFloat() }
        private val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = red; strokeWidth = dp(2).toFloat(); strokeCap = Paint.Cap.ROUND }
        private val carBody = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = red }
        private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(225, 230, 238) }
        private val wheel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        private val caption = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = silver; textSize = dp(9).toFloat(); typeface = Typeface.DEFAULT_BOLD; letterSpacingCompat() }
        private var progress = 0f
        private var animator: ValueAnimator? = null

        fun start() {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 2600L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener { progress = it.animatedValue as Float; invalidate() }
                start()
            }
        }
        fun stop() { animator?.cancel(); animator = null }
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(76))
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat(); val h = height.toFloat()
            canvas.drawRoundRect(RectF(0f, 0f, w, h), dp(14).toFloat(), dp(14).toFloat(), bg)
            canvas.drawText("TRZ LIVE TRACK  •  MINI 4WD", dp(12).toFloat(), dp(15).toFloat(), caption)
            val left = dp(14).toFloat(); val right = w - dp(14).toFloat()
            val top = dp(25).toFloat(); val bottom = h - dp(10).toFloat()
            val trackRect = RectF(left, top, right, bottom)
            canvas.drawRoundRect(trackRect, dp(17).toFloat(), dp(17).toFloat(), lane)
            val mid = (top + bottom) / 2f
            val dashWidth = dp(18).toFloat()
            val startX = left + dp(12) + progress * (right - left - dp(44))
            var dx = left + dp(8).toFloat()
            while (dx < right - dp(8)) { canvas.drawLine(dx, mid, dx + dashWidth, mid, dash); dx += dp(42) }
            // Stylized top-view Mini 4WD racer.
            val carX = startX.coerceIn(left + dp(5), right - dp(34))
            val carY = mid
            canvas.drawRoundRect(RectF(carX, carY - dp(8), carX + dp(34), carY + dp(8)), dp(5).toFloat(), dp(5).toFloat(), carBody)
            canvas.drawRoundRect(RectF(carX + dp(10), carY - dp(6), carX + dp(23), carY + dp(6)), dp(3).toFloat(), dp(3).toFloat(), glass)
            canvas.drawRoundRect(RectF(carX + dp(4), carY - dp(11), carX + dp(11), carY - dp(7)), dp(2).toFloat(), dp(2).toFloat(), wheel)
            canvas.drawRoundRect(RectF(carX + dp(23), carY - dp(11), carX + dp(30), carY - dp(7)), dp(2).toFloat(), dp(2).toFloat(), wheel)
            canvas.drawRoundRect(RectF(carX + dp(4), carY + dp(7), carX + dp(11), carY + dp(11)), dp(2).toFloat(), dp(2).toFloat(), wheel)
            canvas.drawRoundRect(RectF(carX + dp(23), carY + dp(7), carX + dp(30), carY + dp(11)), dp(2).toFloat(), dp(2).toFloat(), wheel)
        }
        private fun Paint.letterSpacingCompat() { /* no-op for broad Android compatibility */ }
    }

    // Compact animated speed gauge for the live performance dashboard.
    private inner class SpeedGaugeView(context: android.content.Context) : View(context) {
        private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(62, 66, 74); style = Paint.Style.STROKE; strokeWidth = dp(7).toFloat(); strokeCap = Paint.Cap.ROUND
        }
        private val active = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = red; style = Paint.Style.STROKE; strokeWidth = dp(7).toFloat(); strokeCap = Paint.Cap.ROUND
        }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = silver; textSize = dp(10).toFloat(); typeface = Typeface.DEFAULT_BOLD; letterSpacingCompat() }
        private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white; textSize = dp(24).toFloat(); typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD) }
        private val arc = RectF()
        private var displayed = 0f
        private var animator: ValueAnimator? = null
        init { setLayerType(View.LAYER_TYPE_SOFTWARE, null) }
        fun animateTo(value: Float) {
            val target = value.coerceIn(0f, 60f)
            animator?.cancel()
            animator = ValueAnimator.ofFloat(displayed, target).apply {
                duration = 420L; interpolator = android.view.animation.DecelerateInterpolator()
                addUpdateListener { displayed = it.animatedValue as Float; invalidate() }
                start()
            }
        }
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(82))
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val left = dp(14).toFloat(); val top = dp(9).toFloat()
            val right = width - dp(14).toFloat(); val bottom = height - dp(7).toFloat()
            arc.set(left, top, right, bottom + dp(24))
            canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), dp(16).toFloat(), dp(16).toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(22,24,29) })
            val cx = width / 2f; val cy = height - dp(7).toFloat()
            val radius = minOf(width * 0.30f, height * 0.70f)
            arc.set(cx-radius, cy-radius, cx+radius, cy+radius)
            canvas.drawArc(arc, 180f, 180f, false, track)
            canvas.drawArc(arc, 180f, 180f * (displayed / 60f), false, active)
            val label = "LIVE PERFORMANCE  •  SPEED"
            canvas.drawText(label, dp(14).toFloat(), dp(22).toFloat(), labelPaint)
            val value = String.format(Locale.US, "%.1f km/h", displayed)
            val tw = valuePaint.measureText(value)
            canvas.drawText(value, (width - tw) / 2f, height - dp(13).toFloat(), valuePaint)
        }
        private fun Paint.letterSpacingCompat() { /* kept native-compatible across Android versions */ }
    }

    // Animated red diagonal streaks used on the splash screen.
    private inner class RacingStreakView(context: android.content.Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = red; alpha = 150 }
        private var offset = 0f
        private var animator: ValueAnimator? = null
        fun start() {
            animator?.cancel()
            animator = ValueAnimator.ofFloat(0f, dp(180).toFloat()).apply {
                duration = 1150L; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
                addUpdateListener { offset = it.animatedValue as Float; invalidate() }
                start()
            }
        }
        fun stop() { animator?.cancel(); animator = null }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val spacing = dp(92).toFloat()
            var x = -height.toFloat() - spacing + offset
            while (x < width + height) {
                val path = android.graphics.Path().apply {
                    moveTo(x, 0f); lineTo(x + dp(18), 0f); lineTo(x + height * 0.55f, height.toFloat()); lineTo(x + height * 0.55f - dp(18), height.toFloat()); close()
                }
                canvas.drawPath(path, paint)
                x += spacing
            }
        }
    }

    private fun text(
        value: String,
        size: Int,
        color: Int,
        bold: Boolean
    ): TextView {

        return TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)

            if (bold) {
                typeface = Typeface.DEFAULT_BOLD
            }
        }
    }

    private fun spaceWidth(width: Int): View {
        return View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(width), 1)
        }
    }

    override fun onDestroy() {
        timerHandler.removeCallbacks(timerTick)
        timerPulse?.cancel()
        if (::splashStreaks.isInitialized) splashStreaks.stop()
        if (::raceTrackView.isInitialized) raceTrackView.stop()
        super.onDestroy()
    }

}