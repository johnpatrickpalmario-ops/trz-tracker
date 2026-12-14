
package com.trz.tracker

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import android.text.InputType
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

    private lateinit var carName: EditText
    private lateinit var speed: EditText
    private lateinit var voltage: EditText
    private lateinit var duration: EditText
    private lateinit var note: EditText
    private lateinit var history: LinearLayout
    private lateinit var bestSpeed: TextView
    private lateinit var totalRuns: TextView

    private fun records() =
        JSONArray(prefs.getString("items", "[]"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        renderHistory()
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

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

    private fun buildScreen() {

        // Scrollable screen
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(24))
            setBackgroundColor(Color.BLACK)
        }

        scroll.addView(root)
        setContentView(scroll)

        // YOUR TRZ BANNER
        try {
            val bannerBitmap = assets.open("trz.banner.png").use {
                android.graphics.BitmapFactory.decodeStream(it)
            }

            val banner = ImageView(this).apply {
                setImageBitmap(bannerBitmap)
                scaleType = ImageView.ScaleType.FIT_CENTER
                adjustViewBounds = true
            }

            root.addView(
                banner,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(8)
                }
            )
        } catch (e: Exception) {
            val fallback = TextView(this).apply {
                text = "TRZ TRACKER"
                textSize = 30f
                gravity = Gravity.CENTER
                setTextColor(red)
                typeface = Typeface.DEFAULT_BOLD
            }
            root.addView(fallback, matchWrap())
        }

        // MAIN CARD
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(16), dp(14), dp(16))
            background = rounded(panel, 24)
        }

        root.addView(card, matchWrap())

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
                height = dp(58)
            }
        )

        // CLEAR BUTTON
        val clear = actionButton(
            "♜  CLEAR RECORDS",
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
        root.addView(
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

        root.addView(history, matchWrap())

        root.addView(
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
                InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_FLAG_DECIMAL or
                    InputType.TYPE_NUMBER_FLAG_SIGNED
            } else {
                InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            }

            background = outline(
                Color.rgb(24, 25, 29),
                14
            )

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
            background = outline(
                Color.rgb(35, 37, 42),
                12
            )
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
    ) = Button(this).apply {

        text = label
        textSize = 16f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(textColor)
        isAllCaps = false
        background = rounded(color, 18)

        setOnClickListener {
            action()
        }
    }

    private fun saveRun() {

        val name = carName.text.toString().trim()

        val sText = speed.text.toString().trim()
        val vText = voltage.text.toString().trim()
        val tText = duration.text.toString().trim()

        if (name.isBlank()) {
            carName.error = "Enter car name"
            return
        }

        val s = if (sText.isBlank()) null else sText.toDoubleOrNull()
        val v = if (vText.isBlank()) null else vText.toDoubleOrNull()
        val t = if (tText.isBlank()) null else tText.toDoubleOrNull()

        if (
            (sText.isNotBlank() && s == null) ||
            (vText.isNotBlank() && v == null) ||
            (tText.isNotBlank() && t == null) ||
            (s != null && s < 0) ||
            (v != null && v < 0) ||
            (t != null && t < 0)
        ) {
            Toast.makeText(
                this,
                "Please check your measurements.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        // At least one measurement must be entered
        if (s == null && v == null && t == null) {
            Toast.makeText(
                this,
                "Enter at least one measurement.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val record = JSONObject().apply {
            put("car", name)
            put("speed", s ?: JSONObject.NULL)
            put("voltage", v ?: JSONObject.NULL)
            put("time", t ?: JSONObject.NULL)
            put("note", note.text.toString().trim())
        }

        val data = records()
        data.put(record)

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
                if (!hasSpeed || value > best) {
                    best = value
                    hasSpeed = true
                }
            }
        }

        bestSpeed.text =
            "BEST SPEED: ${
                if (!hasSpeed) "--"
                else String.format(Locale.getDefault(), "%.1f", best)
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

            if (!r.isNull("speed")) {
                values.addView(
                    text(
                        String.format(
                            Locale.getDefault(),
                            "%.1f km/h",
                            r.optDouble("speed")
                        ),
                        15,
                        white,
                        true
                    ),
                    weightedSmall()
                )
            }

            if (!r.isNull("voltage")) {
                values.addView(
                    text(
                        String.format(
                            Locale.getDefault(),
                            "%.2f V",
                            r.optDouble("voltage")
                        ),
                        15,
                        white,
                        true
                    ),
                    weightedSmall()
                )
            }

            if (!r.isNull("time")) {
                values.addView(
                    text(
                        String.format(
                            Locale.getDefault(),
                            "%.1f sec",
                            r.optDouble("time")
                        ),
                        15,
                        white,
                        true
                    ),
                    weightedSmall()
                )
            }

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
    ) = TextView(this).apply {

        text = value
        textSize = size.toFloat()
        setTextColor(color)

        if (bold) {
            typeface = Typeface.DEFAULT_BOLD
        }
    }

    private fun spaceWidth(width: Int) =
        android.view.View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                dp(width),
                1
            )
        }

    private fun weighted() =
        LinearLayout.LayoutParams(0, dp(172), 1f)

    private fun weightedSmall() =
        LinearLayout.LayoutParams(0, -2, 1f)
}
