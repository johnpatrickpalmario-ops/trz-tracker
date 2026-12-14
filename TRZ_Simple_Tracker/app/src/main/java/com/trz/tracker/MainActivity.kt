
package com.trz.tracker

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import android.media.AudioRecord
import android.media.AudioFormat
import android.media.MediaRecorder
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraManager
import android.content.pm.PackageManager
import android.os.Process
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.math.log10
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
    private lateinit var rpmTab: Button
    private lateinit var rpmScreen: LinearLayout
    private lateinit var rpmValue: TextView
    private lateinit var rpmStatus: TextView
    private lateinit var rpmPeak: TextView
    private lateinit var rpmAverage: TextView
    private lateinit var rpmSignal: TextView
    private lateinit var rpmMinimum: TextView
    private lateinit var rpmFrequency: TextView
    private lateinit var rpmSpectrum: LinearLayout
    private lateinit var rpmSavedHistory: LinearLayout
    private var rpmPulsesPerRev = 1
    @Volatile private var micCalibrationRequested = false
    @Volatile private var micNoiseFloor = 0.0
    private var rpmMinimumValue = Int.MAX_VALUE
    private var rpmSavedValues = mutableListOf<String>()
    private lateinit var flashControlsView: LinearLayout
    private var rpmMode = "MICROPHONE"
    private var rpmRunning = false
    private var rpmPeakValue = 0
    private var rpmSamples = mutableListOf<Int>()
    private var audioRecord: AudioRecord? = null
    private var rpmThread: Thread? = null
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private val vibrationSamples = ArrayDeque<Float>()
    private var cameraManager: CameraManager? = null
    private var cameraId: String? = null
    private var strobeHz = 10
    private var strobeOn = false
    private val strobeHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var strobeRunnable: Runnable? = null
    private lateinit var timerDisplay: TextView
    private lateinit var lapHistory: LinearLayout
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
        trackerTab = actionButton("TRACKER", red, white) { showTab(0) }
        timerTab = actionButton("TIMER", tile, white) { showTab(1) }
        rpmTab = actionButton("RPM READER", tile, white) { showTab(2) }
        tabs.addView(trackerTab, LinearLayout.LayoutParams(0, dp(48), 1f))
        tabs.addView(spaceWidth(4))
        tabs.addView(timerTab, LinearLayout.LayoutParams(0, dp(48), 1f))
        tabs.addView(spaceWidth(4))
        tabs.addView(rpmTab, LinearLayout.LayoutParams(0, dp(48), 1f))
        root.addView(tabs, matchWrap().apply { bottomMargin = dp(10) })

        trackerScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(trackerScreen, matchWrap())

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
        buildRpmScreen()
        showTab(0)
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

    private fun showTab(tab: Int) {
        trackerScreen.visibility = if (tab == 0) View.VISIBLE else View.GONE
        timerScreen.visibility = if (tab == 1) View.VISIBLE else View.GONE
        rpmScreen.visibility = if (tab == 2) View.VISIBLE else View.GONE
        trackerTab.background = carbonButton(if (tab == 0) red else tile, 12)
        timerTab.background = carbonButton(if (tab == 1) red else tile, 12)
        rpmTab.background = carbonButton(if (tab == 2) red else tile, 12)
        if (tab != 2) stopRpmReading()
    }

    private fun buildRpmScreen() {
        rpmScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(18))
            background = carbonPanel(22)
            visibility = View.GONE
        }
        rpmScreen.addView(text("TRZ RPM READER", 22, white, true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.08f
        }, matchWrap())
        rpmScreen.addView(text("PHONE-BASED MOTOR SPEED ESTIMATOR", 10, muted, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, dp(18))
        }, matchWrap())

        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("MICROPHONE", "VIBRATION", "FLASH").forEachIndexed { index, mode ->
            val label = when (mode) { "MICROPHONE" -> "MIC"; "VIBRATION" -> "VIBRATION"; else -> "FLASH" }
            val b = actionButton(label, if (index == 0) red else tile, white) { selectRpmMode(mode) }
            modeRow.addView(b, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                if (index > 0) leftMargin = dp(5)
            })
        }
        rpmScreen.addView(modeRow, matchWrap())

        val display = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = rounded(Color.rgb(15, 17, 21), 20)
            setPadding(dp(12), dp(24), dp(12), dp(24))
        }
        display.addView(text("LIVE RPM", 13, silver, true).apply { gravity = Gravity.CENTER })
        rpmValue = text("0 RPM", 42, red, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        }
        display.addView(rpmValue, matchWrap())
        rpmStatus = text("READY • SELECT A READING MODE", 11, muted, true).apply { gravity = Gravity.CENTER }
        display.addView(rpmStatus, matchWrap())
        rpmScreen.addView(display, matchWrap().apply { topMargin = dp(16); bottomMargin = dp(14) })

        val stats = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(tile, 14); setPadding(dp(12), dp(12), dp(12), dp(12)) }
        val statsTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        rpmPeak = text("MAX: 0", 13, white, true)
        rpmMinimum = text("MIN: --", 13, white, true)
        rpmAverage = text("AVG: 0", 13, white, true)
        statsTop.addView(rpmPeak, LinearLayout.LayoutParams(0, -2, 1f))
        statsTop.addView(rpmMinimum, LinearLayout.LayoutParams(0, -2, 1f))
        statsTop.addView(rpmAverage, LinearLayout.LayoutParams(0, -2, 1f))
        stats.addView(statsTop, matchWrap())
        rpmSignal = text("SIGNAL: WAITING", 12, silver, true)
        stats.addView(rpmSignal, matchWrap().apply { topMargin = dp(9) })
        rpmFrequency = text("FREQUENCY: -- Hz", 12, silver, true)
        stats.addView(rpmFrequency, matchWrap().apply { topMargin = dp(6) })
        rpmScreen.addView(stats, matchWrap())

        rpmScreen.addView(text("LIVE FREQUENCY SPECTRUM", 11, muted, true).apply {
            setPadding(0, dp(14), 0, dp(5))
        }, matchWrap())
        rpmSpectrum = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            background = rounded(Color.rgb(15, 17, 21), 10)
            setPadding(dp(7), dp(7), dp(7), dp(7))
        }
        repeat(24) {
            val bar = View(this).apply { setBackgroundColor(if (it == 8) red else Color.rgb(105, 116, 132)) }
            rpmSpectrum.addView(bar, LinearLayout.LayoutParams(0, dp(3), 1f).apply { leftMargin = dp(1); rightMargin = dp(1) })
        }
        rpmScreen.addView(rpmSpectrum, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(58)))

        val scaleLabel = text("RPM SCALE: 1 SOUND PULSE / REV", 11, silver, true)
        val scaleSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                (1..12).map { "$it pulse${if (it == 1) "" else "s"} / revolution" })
            setSelection(0)
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    rpmPulsesPerRev = position + 1
                    scaleLabel.text = "RPM SCALE: $rpmPulsesPerRev SOUND PULSE${if (rpmPulsesPerRev == 1) "" else "S"} / REV"
                }
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            }
        }
        rpmScreen.addView(scaleLabel, matchWrap().apply { topMargin = dp(12) })
        rpmScreen.addView(scaleSpinner, matchWrap())

        val calibrationButton = actionButton("CALIBRATE NOISE (MOTOR OFF)", tile, white) {
            if (rpmMode != "MICROPHONE") {
                Toast.makeText(this, "Select MICROPHONE mode first.", Toast.LENGTH_SHORT).show()
            } else if (!rpmRunning) {
                Toast.makeText(this, "Tap START READING, then calibrate with the motor OFF.", Toast.LENGTH_SHORT).show()
            } else {
                micCalibrationRequested = true
                rpmStatus.text = "CALIBRATING • KEEP MOTOR OFF AND STAY QUIET"
            }
        }
        rpmScreen.addView(calibrationButton, matchWrap().apply { topMargin = dp(10) })

        rpmScreen.addView(text("SAVED RPM READINGS", 13, silver, true).apply {
            setPadding(0, dp(18), 0, dp(8))
        }, matchWrap())
        rpmSavedHistory = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        rpmScreen.addView(rpmSavedHistory, matchWrap())
        val saveRpmButton = actionButton("SAVE CURRENT READING", red, white) { saveRpmReading() }
        rpmScreen.addView(saveRpmButton, matchWrap().apply { topMargin = dp(10) })
        val clearRpmButton = actionButton("CLEAR SAVED RPM READINGS", tile, white) { clearRpmReadings() }
        rpmScreen.addView(clearRpmButton, matchWrap().apply { topMargin = dp(7) })
        renderSavedRpmReadings()

        val flashControls = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE; setPadding(0, dp(14), 0, dp(4)) }
        flashControlsView = flashControls
        val flashLabel = text("FLASH STROBE RATE: 10 Hz", 13, silver, true)
        val flashSlider = SeekBar(this).apply { max = 19; progress = 9; progressTintList = android.content.res.ColorStateList.valueOf(red); thumbTintList = android.content.res.ColorStateList.valueOf(red) }
        flashSlider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { strobeHz = progress + 1; flashLabel.text = "FLASH STROBE RATE: $strobeHz Hz  •  ${strobeHz * 60} RPM"; if (rpmRunning && rpmMode == "FLASH") startStrobe() }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        flashControls.addView(flashLabel, matchWrap()); flashControls.addView(flashSlider, matchWrap())
        rpmScreen.addView(flashControls, matchWrap())
        val modeHint = text("MIC: audio-frequency estimate. VIBRATION: phone sensor estimate. FLASH: tune the strobe until a marked rotating part appears stationary. Results depend on motor, mounting and phone hardware.", 11, muted, false).apply { setPadding(0, dp(14), 0, dp(12)) }
        rpmScreen.addView(modeHint, matchWrap())
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        controls.addView(actionButton("START READING", red, white) { startRpmReading(flashControls) }, LinearLayout.LayoutParams(0, dp(56), 1f))
        controls.addView(spaceWidth(8))
        controls.addView(actionButton("STOP", tile, white) { stopRpmReading(); rpmStatus.text = "READING STOPPED" }, LinearLayout.LayoutParams(0, dp(56), 1f))
        rpmScreen.addView(controls, matchWrap())
        root.addView(rpmScreen, matchWrap())
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        cameraManager = getSystemService(CAMERA_SERVICE) as CameraManager
        cameraId = try { cameraManager?.cameraIdList?.firstOrNull { id -> cameraManager?.getCameraCharacteristics(id)?.get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } } catch (_: Exception) { null }
    }

    private fun selectRpmMode(mode: String) {
        stopRpmReading()
        rpmMode = mode
        rpmValue.text = "0 RPM"
        rpmStatus.text = when (mode) {
            "MICROPHONE" -> "MICROPHONE MODE • CALIBRATION ADVISED"
            "VIBRATION" -> if (accelerometer == null) "ACCELEROMETER NOT AVAILABLE" else "VIBRATION MODE • PLACE PHONE SECURELY"
            else -> if (cameraId == null) "PHONE FLASH NOT AVAILABLE" else "FLASH MODE • MANUAL STROBE TUNING"
        }
        flashControlsView.visibility = if (mode == "FLASH") View.VISIBLE else View.GONE
    }

    private fun startRpmReading(flashControls: LinearLayout) {
        if (rpmRunning) return
        rpmRunning = true
        rpmPeakValue = 0
        rpmMinimumValue = Int.MAX_VALUE
        rpmSamples.clear()
        micCalibrationRequested = false
        rpmPeak.text = "MAX: 0"; rpmMinimum.text = "MIN: --"; rpmAverage.text = "AVG: 0"; rpmSignal.text = "SIGNAL: WAITING"
        rpmFrequency.text = "FREQUENCY: -- Hz"
        when (rpmMode) {
            "MICROPHONE" -> {
                if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    rpmRunning = false
                    requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 4101)
                    rpmStatus.text = "ALLOW MICROPHONE, THEN TAP START AGAIN"
                    return
                }
                startMicrophoneReader()
            }
            "VIBRATION" -> {
                val sensor = accelerometer
                if (sensor == null) { rpmRunning = false; rpmStatus.text = "NO ACCELEROMETER FOUND"; return }
                vibrationSamples.clear()
                sensorManager?.registerListener(vibrationListener, sensor, SensorManager.SENSOR_DELAY_GAME)
                rpmStatus.text = "MEASURING VIBRATION • ESTIMATE"
            }
            else -> {
                if (cameraId == null) { rpmRunning = false; rpmStatus.text = "NO FLASH AVAILABLE"; return }
                if (checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                    rpmRunning = false
                    requestPermissions(arrayOf(android.Manifest.permission.CAMERA), 4102)
                    rpmStatus.text = "ALLOW CAMERA, THEN TAP START AGAIN"
                    return
                }
                startStrobe()
                rpmStatus.text = "STROBE ACTIVE • ${strobeHz * 60} RPM SETTING"
                rpmValue.text = "${strobeHz * 60} RPM"
                rpmSignal.text = "SIGNAL: MANUAL"
            }
        }
    }

    private fun startMicrophoneReader() {
        val rate = 16000
        val frameSize = 2048
        val minSize = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minSize <= 0) { rpmRunning = false; rpmStatus.text = "MICROPHONE INITIALIZATION FAILED"; return }
        try {
            val recorder = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minSize, frameSize * 4))
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release(); rpmRunning = false; rpmStatus.text = "MICROPHONE NOT INITIALIZED"; return
            }
            audioRecord = recorder
            recorder.startRecording()
            rpmStatus.text = "LISTENING • PLACE PHONE NEAR MOTOR"
            rpmThread = Thread {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                val buffer = ShortArray(frameSize)
                var calibrationFrames = 0
                var calibrationTotal = 0.0
                while (rpmRunning && !Thread.currentThread().isInterrupted) {
                    val count = recorder.read(buffer, 0, buffer.size, AudioRecord.READ_BLOCKING)
                    if (count == frameSize) {
                        val samples = DoubleArray(frameSize)
                        var sumSquares = 0.0
                        var mean = 0.0
                        for (i in 0 until frameSize) { val v = buffer[i].toDouble(); mean += v; sumSquares += v * v }
                        mean /= frameSize
                        val rms = sqrt(sumSquares / frameSize)
                        if (micCalibrationRequested) {
                            calibrationTotal += rms
                            calibrationFrames++
                            if (calibrationFrames >= 20) {
                                micNoiseFloor = calibrationTotal / calibrationFrames
                                micCalibrationRequested = false
                                calibrationFrames = 0
                                calibrationTotal = 0.0
                                runOnUiThread { rpmStatus.text = "NOISE CALIBRATED • FLOOR ${micNoiseFloor.toInt()} • START MOTOR" }
                            }
                            continue
                        }
                        if (rms < maxOf(90.0, micNoiseFloor * 1.8)) {
                            runOnUiThread { rpmStatus.text = "LOW AUDIO • MOVE PHONE CLOSER / CHECK MOTOR" }
                            continue
                        }
                        for (i in 0 until frameSize) {
                            val hann = 0.5 - 0.5 * kotlin.math.cos(2.0 * Math.PI * i / (frameSize - 1))
                            samples[i] = (buffer[i].toDouble() - mean) * hann
                        }
                        val spectrum = calculateFftMagnitudes(samples)
                        val binHz = rate.toDouble() / frameSize
                        val minBin = (30.0 / binHz).toInt().coerceAtLeast(1)
                        val maxBin = (1500.0 / binHz).toInt().coerceAtMost(spectrum.size - 2)
                        var peakBin = 0
                        var peakMagnitude = 0.0
                        var totalMagnitude = 0.0
                        for (bin in minBin..maxBin) {
                            val magnitude = spectrum[bin]
                            totalMagnitude += magnitude
                            if (magnitude > peakMagnitude) { peakMagnitude = magnitude; peakBin = bin }
                        }
                        if (peakBin > 0 && peakMagnitude > 0.0) {
                            val left = spectrum[peakBin - 1]
                            val center = spectrum[peakBin]
                            val right = spectrum[peakBin + 1]
                            val denom = left - 2.0 * center + right
                            val correction = if (abs(denom) > 1e-12) (0.5 * (left - right) / denom).coerceIn(-0.5, 0.5) else 0.0
                            val frequency = (peakBin + correction) * binHz
                            val rpm = (frequency * 60.0 / rpmPulsesPerRev).toInt()
                            val concentration = (peakMagnitude / (totalMagnitude + 1e-9) * 100.0).toInt().coerceIn(0, 100)
                            if (rpm in 300..120000) {
                                val bars = (minBin..maxBin step maxOf(1, (maxBin - minBin) / 24)).take(24).map { spectrum[it] }
                                runOnUiThread {
                                    updateRpm(rpm, concentration)
                                    rpmFrequency.text = String.format(Locale.US, "FREQUENCY: %.1f Hz  •  SCALE: %d", frequency, rpmPulsesPerRev)
                                    updateSpectrumBars(bars)
                                }
                            } else {
                                runOnUiThread { rpmStatus.text = "FREQUENCY FOUND • ADJUST RPM SCALE" }
                            }
                        }
                    } else if (count < 0) {
                        runOnUiThread { rpmStatus.text = "MICROPHONE READ ERROR: $count" }
                        break
                    }
                }
            }.also { it.start() }
        } catch (e: Exception) {
            rpmRunning = false
            rpmStatus.text = "MICROPHONE ERROR: ${e.message ?: "UNAVAILABLE"}"
        }
    }

    // In-place radix-2 Cooley-Tukey FFT. Returns the positive-frequency magnitudes.
    private fun calculateFftMagnitudes(input: DoubleArray): DoubleArray {
        val n = input.size
        val real = input.copyOf()
        val imag = DoubleArray(n)
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val temp = real[i]; real[i] = real[j]; real[j] = temp
            }
        }
        var length = 2
        while (length <= n) {
            val angle = -2.0 * Math.PI / length
            val wLenReal = kotlin.math.cos(angle)
            val wLenImag = kotlin.math.sin(angle)
            var base = 0
            while (base < n) {
                var wReal = 1.0
                var wImag = 0.0
                for (k in 0 until length / 2) {
                    val even = base + k
                    val odd = even + length / 2
                    val oddReal = real[odd] * wReal - imag[odd] * wImag
                    val oddImag = real[odd] * wImag + imag[odd] * wReal
                    real[odd] = real[even] - oddReal
                    imag[odd] = imag[even] - oddImag
                    real[even] += oddReal
                    imag[even] += oddImag
                    val nextWReal = wReal * wLenReal - wImag * wLenImag
                    wImag = wReal * wLenImag + wImag * wLenReal
                    wReal = nextWReal
                }
                base += length
            }
            length = length shl 1
        }
        return DoubleArray(n / 2) { index -> sqrt(real[index] * real[index] + imag[index] * imag[index]) }
    }

    private fun updateSpectrumBars(values: List<Double>) {
        if (!::rpmSpectrum.isInitialized) return
        val maxValue = values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        for (i in 0 until rpmSpectrum.childCount) {
            val bar = rpmSpectrum.getChildAt(i)
            val value = values.getOrNull(i) ?: 0.0
            val height = dp(4 + (value / maxValue * 42).toInt())
            bar.layoutParams = (bar.layoutParams as LinearLayout.LayoutParams).apply { this.height = height }
            bar.setBackgroundColor(if (value / maxValue > 0.72) red else Color.rgb(105, 116, 132))
        }
        rpmSpectrum.requestLayout()
    }

    private val vibrationListener = object : SensorEventListener {
        private var lastUpdate = 0L
        override fun onSensorChanged(event: SensorEvent) {
            if (!rpmRunning || rpmMode != "VIBRATION") return
            val now = System.currentTimeMillis()
            val magnitude = kotlin.math.sqrt(event.values[0]*event.values[0] + event.values[1]*event.values[1] + event.values[2]*event.values[2])
            vibrationSamples.addLast(magnitude)
            while (vibrationSamples.size > 128) vibrationSamples.removeFirst()
            if (now - lastUpdate < 500 || vibrationSamples.size < 64) return
            lastUpdate = now
            val values = vibrationSamples.toList()
            val mean = values.average()
            val centered = values.map { it - mean }
            var bestLag = 0; var best = 0.0
            for (lag in 2..minOf(40, centered.size / 2)) {
                var corr = 0.0; var energy = 0.0
                for (i in 0 until centered.size - lag) { corr += centered[i] * centered[i + lag]; energy += centered[i] * centered[i] }
                val score = if (energy > 0) corr / energy else 0.0
                if (score > best) { best = score; bestLag = lag }
            }
            if (bestLag > 0 && best > 0.25) updateRpm((100.0 / bestLag * 60).toInt(), (best * 100).toInt().coerceIn(0,100))
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    private fun updateRpm(value: Int, signal: Int) {
        if (!rpmRunning || value <= 0) return
        rpmValue.text = String.format(Locale.US, "%,d RPM", value)
        rpmPeakValue = maxOf(rpmPeakValue, value)
        rpmMinimumValue = minOf(rpmMinimumValue, value)
        rpmSamples.add(value); if (rpmSamples.size > 120) rpmSamples.removeAt(0)
        rpmPeak.text = String.format(Locale.US, "MAX: %,d", rpmPeakValue)
        rpmMinimum.text = String.format(Locale.US, "MIN: %,d", rpmMinimumValue)
        rpmAverage.text = String.format(Locale.US, "AVG: %,d", rpmSamples.average().toInt())
        rpmSignal.text = if (signal >= 35) "SIGNAL LOCKED • $signal%" else "WEAK SIGNAL • $signal%"
        rpmStatus.text = if (signal >= 35) "LIVE FFT ESTIMATE • CHECK SCALE CALIBRATION" else "SEARCHING FOR A STRONGER MOTOR TONE"
    }

    private fun saveRpmReading() {
        val value = rpmValue.text.toString().replace(",", "").substringBefore(" ").toIntOrNull() ?: 0
        if (value <= 0) {
            Toast.makeText(this, "No RPM reading to save yet.", Toast.LENGTH_SHORT).show()
            return
        }
        val stamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(java.util.Date())
        val record = "$stamp | ${String.format(Locale.US, "%,d", value)} RPM | MAX ${String.format(Locale.US, "%,d", rpmPeakValue)} | AVG ${if (rpmSamples.isEmpty()) value else rpmSamples.average().toInt()} | $rpmMode"
        rpmSavedValues.add(0, record)
        while (rpmSavedValues.size > 50) rpmSavedValues.removeAt(rpmSavedValues.lastIndex)
        prefs.edit().putString("rpm_saved", JSONArray(rpmSavedValues).toString()).apply()
        renderSavedRpmReadings()
        Toast.makeText(this, "RPM reading saved.", Toast.LENGTH_SHORT).show()
    }

    private fun clearRpmReadings() {
        AlertDialog.Builder(this)
            .setTitle("Clear saved RPM readings?")
            .setMessage("This will delete all saved RPM measurements on this device.")
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("CLEAR") { _, _ ->
                rpmSavedValues.clear()
                prefs.edit().remove("rpm_saved").apply()
                renderSavedRpmReadings()
            }.show()
    }

    private fun renderSavedRpmReadings() {
        if (!::rpmSavedHistory.isInitialized) return
        rpmSavedHistory.removeAllViews()
        val saved = try { JSONArray(prefs.getString("rpm_saved", "[]")) } catch (_: Exception) { JSONArray() }
        rpmSavedValues.clear()
        for (i in 0 until saved.length()) rpmSavedValues.add(saved.optString(i))
        if (rpmSavedValues.isEmpty()) {
            rpmSavedHistory.addView(text("No saved measurements yet.", 11, muted, false).apply { gravity = Gravity.CENTER })
            return
        }
        rpmSavedValues.take(10).forEach { item ->
            rpmSavedHistory.addView(text(item, 10, white, false).apply {
                setPadding(dp(10), dp(9), dp(10), dp(9))
                background = rounded(Color.rgb(31, 34, 40), 8)
            }, matchWrap().apply { bottomMargin = dp(5) })
        }
        if (rpmSavedValues.size > 10) rpmSavedHistory.addView(text("+ ${rpmSavedValues.size - 10} older readings saved", 10, muted, false))
    }

    private fun startStrobe() {
        stopStrobe()
        val id = cameraId ?: return
        val halfPeriod = (500L / strobeHz).coerceAtLeast(20L)
        var on = false
        strobeRunnable = object : Runnable {
            override fun run() {
                if (!rpmRunning || rpmMode != "FLASH") return
                on = !on
                try { cameraManager?.setTorchMode(id, on) } catch (_: Exception) {}
                strobeHandler.postDelayed(this, if (on) halfPeriod else halfPeriod)
            }
        }
        strobeHandler.post(strobeRunnable!!)
    }

    private fun stopStrobe() {
        strobeRunnable?.let { strobeHandler.removeCallbacks(it) }
        strobeRunnable = null
        try { cameraId?.let { cameraManager?.setTorchMode(it, false) } } catch (_: Exception) {}
    }

    private fun stopRpmReading() {
        rpmRunning = false
        rpmThread?.interrupt(); rpmThread = null
        try { audioRecord?.stop() } catch (_: Exception) {}
        try { audioRecord?.release() } catch (_: Exception) {}
        audioRecord = null
        sensorManager?.unregisterListener(vibrationListener)
        stopStrobe()
    }

    private fun currentElapsed(): Long =
        elapsedBeforeStart + if (timerRunning)
            android.os.SystemClock.elapsedRealtime() - timerStartedAt else 0L

    private fun startTimer() {
        if (timerRunning) return
        timerStartedAt = android.os.SystemClock.elapsedRealtime()
        timerRunning = true
        timerHandler.removeCallbacks(timerTick)
        timerHandler.post(timerTick)
    }

    private fun stopTimer() {
        if (!timerRunning) return
        elapsedBeforeStart = currentElapsed()
        timerRunning = false
        timerHandler.removeCallbacks(timerTick)
        timerDisplay.text = formatTime(elapsedBeforeStart)
    }

    private fun resetTimer() {
        timerRunning = false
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

        renderHistory()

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
        stopRpmReading()
        super.onDestroy()
    }
}
