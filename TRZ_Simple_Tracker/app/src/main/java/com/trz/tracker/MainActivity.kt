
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

    private fun buildScreen() {

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
            setBackgroundColor(Color.BLACK)
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.BLACK)
            addView(root)
        }

        setContentView(scroll)

        // LARGE TRZ LOGO
        val logoBitmap = assets.open("trz_logo.png").use {
            android.graphics.BitmapFactory.decodeStream(it)
        }

        val logo = ImageView(this).apply {
            setImageBitmap(logoBitmap)
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
        }

        root.addView(
            logo,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(190)
            ).apply {
                bottomMargin = dp(2)
            }
        )

        // TRZ TRACKER TITLE
        root.addView(
            text("TRZ TRACKER", 34, red, true).apply {
                gravity = Gravity.CENTER
                typeface = Typeface.create(
                    "sans-serif-black",
                    Typeface.BOLD_ITALIC
                )
            },
            matchWrap()
        )

        root.addView(
            text(
                "T A M I Y A   R A C I N G   Z O N E",
                13,
                white,
                true
            ).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(2), 0, dp(18))
            },
            matchWrap()
        )

        // MAIN TRACKER CARD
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

        // SAVE RUN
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

        // CLEAR RECORDS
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
            },
            matchWrap()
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
            },
            matchWrap()
        )
    }

    private fun editField(
        hintText: String,
        numeric: Boolean
    ): EditText = EditText(this).apply {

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
            LinearLayout.LayoutParams(-1, dp(52)).apply {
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
        val s = speed.text.toString().toDoubleOrNull()
        val v = voltage.text.toString().toDoubleOrNull()
        val t = duration.text.toString().toDoubleOrNull()

        if (name.isBlank()) {
            carName.error = "Enter car name"
            return
        }

        if (s == null || v == null || t == null ||
            s < 0 || v < 0 || t < 0
        ) {
            Toast.makeText(
                this,
                "Enter speed, voltage and time first.",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val data = records()

        data.put(
            JSONObject().apply {
                put("car", name)
                put("speed", s)
                put("voltage", v)
                put("time", t)
                put("note", note.text.toString().trim())
            }
        )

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

        for (i in 0 until data.length()) {
            best = maxOf(
                best,
                data.getJSONObject(i).optDouble("speed")
            )
        }

        bestSpeed.text =
            "BEST SPEED: ${
                if (data.length() == 0) "--"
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
            layoutParams = LinearLayout.LayoutParams(dp(width), 1)
        }

    private fun weighted() =
        LinearLayout.LayoutParams(0, dp(172), 1f)

    private fun weightedSmall() =
        LinearLayout.LayoutParams(0, -2, 1f)

    private fun dp(value: Int) =
        (value * resources.displayMetrics.density).toInt()

    private fun matchWrap() =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
}
