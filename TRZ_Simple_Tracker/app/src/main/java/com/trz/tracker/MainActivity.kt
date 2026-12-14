
package com.trz.tracker

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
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

        showBootSplash()
    }

    private fun showBootSplash() {
        @Suppress("DEPRECATION")
        window.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN,
