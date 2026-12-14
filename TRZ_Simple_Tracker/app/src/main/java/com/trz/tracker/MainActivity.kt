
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
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity() {

    private val prefs by lazy {
        getSharedPreferences("trz_records", MODE_PRIVATE)
    }

    private val panel = Color.rgb(20, 21, 25)
    private val tile = Color.rgb(39, 42, 51)
    private val red = Color.rgb(239, 25, 43)
    private val white = Color.rgb(248, 249, 251)
    private val muted = Color.rgb(166, 170, 180)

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
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        if (android.os.Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(true)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = 0
            window.clearFlags(
                android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
            )
        }

        showTrzSplash()
    }

    private fun showTrzSplash() {
        val splash = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(dp(24), dp(20), dp(24), dp(20))
        }

        val logo = ImageView(this).apply {
            try {
                setImageDrawable(
                    assets.open("trz.banner.png").use { stream ->
                        android.graphics.drawable.Drawable.createFromStream(stream, null)
                    }
                )
            } catch (e: Exception) {
                // Keep the splash usable if the banner asset is missing.
                setBackgroundColor(Color.BLACK)
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            alpha = 0f
            scaleX = 0.94f
            scaleY = 0.94f
            contentDescription = "TRZ Tracker"
        }

        splash.addView(
            logo,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(220)
            )
        )

        val loadingText = TextView(this).apply {
            text = "INITIALIZING TRZ TRACKER"
            textSize = 13f
            letterSpacing = 0.16f
            gravity = Gravity.CENTER
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            alpha = 0.45f
            setPadding(0, dp(22), 0, dp(14))
        }
        splash.addView(loadingText, matchWrap())

        val progress = ProgressBar(
            this,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            isIndeterminate = true
            progressTintList = android.content.res.ColorStateList.valueOf(red)
            indeterminateTintList = android.content.res.ColorStateList.valueOf(red)
        }
        splash.addView(
            progress,
            LinearLayout.LayoutParams(dp(190), dp(5))
        )

        setContentView(splash)

        logo.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(750L)
            .start()

        loadingText.animate()
            .alpha(1f)
            .setDuration(650L)
            .withEndAction {
                loadingText.animate()
                    .alpha(0.45f)
                    .setDuration(650L)
                    .withEndAction {
                        if (!isFinishing && !isDestroyed) {
                            loadingText.animate().alpha(1f).setDuration(650L).start()
                        }
                    }
                    .start()
            }
            .start()

        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (!isFinishing && !isDestroyed) {
                buildScreen()
                renderHistory()
                animateMainScreenEntrance()
            }
        }, 2000L)
    }

    private fun animateMainScreenEntrance() {
        val content = findViewById<ViewGroup>(android.R.id.content)
            .getChildAt(0) ?: return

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

    private fun matchWrap() =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

    private fun weighted() =
        LinearLayout.LayoutParams(0, dp(172), 1f)

    private fun weightedSmall() =
        LinearLayout.LayoutParams(0, -2, 1f)

    private fun buildScreen() {

        // Main vertical layout
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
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
                dp(190)
            ).apply {
                bottomMargin = dp(8)
            }
        )

        // TRACKER / TIMER TABS
        val tabs = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(panel, 16)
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

        // FORM CARD
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(16), dp(14), dp(16))
            background = rounded(panel, 24)
        }

        trackerScreen.addView(card, matchWrap())

        // CAR NAME
        carName = editField("CAR NAME (e.g. DASH-1)", false)

        card.addView(
            carName,
            matchWrap().apply {
                height = dp(58)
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
                height = dp(58)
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
                height = dp(62)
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
                topMargin = dp(10)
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
                "RUN HISTORY  •  BEST SPEED  •  PREVIOUS RECORDS",
                12,
                muted,
                true
            ).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(20), 0, dp(12))
            }
        )

        history = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        trackerScreen.addView(history, matchWrap())

        trackerScreen.addView(
            text(
                "Your records are saved on this phone.",
                11,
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
            background = rounded(panel, 22)
            visibility = View.GONE
        }

        timerDisplay = text("00:00.000", 38, red, true).apply {
            gravity = Gravity.CENTER
            typeface = Typeface.MONOSPACE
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
        trackerScreen.visibility = if (showTracker) View.VISIBLE else View.GONE
        timerScreen.visibility = if (showTracker) View.GONE else View.VISIBLE
        trackerTab.background = rounded(if (showTracker) red else tile, 12)
        timerTab.background = rounded(if (showTracker) tile else red, 12)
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
                background = rounded(tile, 12)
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

            background = outline(Color.rgb(24, 25, 29), 14)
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
            setPadding(dp(5), dp(12), dp(5), dp(10))
            background = rounded(tile, 18)
        }

        box.addView(
            text(label, 14, white, true).apply {
                gravity = Gravity.CENTER
            }
        )

        val input = editField("", true).apply {
            textSize = 22f
            gravity = Gravity.CENTER
            background = outline(Color.rgb(35, 37, 42), 12)
            setPadding(dp(3), 0, dp(3), 0)
        }

        onInput(input)

        box.addView(
            input,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(52)
            ).apply {
                topMargin = dp(10)
                bottomMargin = dp(7)
            }
        )

        box.addView(
            text(unit, 11, muted, false).apply {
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
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textColor)
            isAllCaps = false
            background = rounded(color, 18)
            setOnClickListener { action() }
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
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = rounded(panel, 15)
            }

            row.addView(
                text(r.optString("car"), 19, red, true)
            )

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
                text(speedText, 14, white, true),
                weightedSmall()
            )

            values.addView(
                text(voltageText, 14, white, true),
                weightedSmall()
            )

            values.addView(
                text(timeText, 14, white, true),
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
        super.onDestroy()
    }
}
