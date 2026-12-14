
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
        }, matchWrap(}
