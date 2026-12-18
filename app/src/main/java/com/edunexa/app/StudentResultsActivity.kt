package com.edunexa.app

import android.graphics.Color
import android.os.Bundle
import android.widget.*
import com.edunexa.app.data.SchoolResultRepository
import com.google.android.material.card.MaterialCardView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StudentResultsActivity : EduActivity() {
    private val repo = SchoolResultRepository()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun number(value: Any?): Double = (value as? Number)?.toDouble() ?: 0.0
    private fun dateLabel(value: Any?): String {
        val timestamp = (value as? Number)?.toLong() ?: return "Date unavailable"
        if (timestamp <= 0L) return "Date unavailable"
        return runCatching { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(timestamp)) }
            .getOrDefault("Date unavailable")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(24))
        }
        setContentView(ScrollView(this).apply { addView(root) })

        root.addView(TextView(this).apply {
            text = "My Performance"
            textSize = 27f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.parseColor("#20243A"))
        })
        val status = TextView(this).apply {
            text = "Your published school result history"
            textSize = 14f
            setTextColor(Color.parseColor("#687086"))
            setPadding(0, dp(7), 0, dp(10))
        }
        root.addView(status)
        val refresh = Button(this).apply { text = "Refresh Results"; isAllCaps = false }
        root.addView(refresh)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(content)

        fun load() {
            status.text = "Loading published results…"
            refresh.text = "Refresh Results"
            refresh.isEnabled = false
            content.removeAllViews()
            repo.myResults({ rows ->
                refresh.isEnabled = true
                content.removeAllViews()
                if (rows.isEmpty()) {
                    status.text = "No published results yet"
                    content.addView(TextView(this).apply {
                        text = "Your school-published marks will appear here when your school publishes them."
                        textSize = 15f
                        setTextColor(Color.parseColor("#687086"))
                        setPadding(0, dp(16), 0, dp(16))
                    })
                    return@myResults
                }

                val percentages = rows.map { number(it["percentage"]) }
                val average = percentages.average()
                val passed = rows.count { it["result"] == "PASS" }
                val failed = rows.size - passed
                status.text = "${rows.size} published subject result(s) • Latest first"

                val summary = MaterialCardView(this).apply {
                    radius = dp(20).toFloat()
                    cardElevation = dp(2).toFloat()
                    setCardBackgroundColor(Color.parseColor("#F4F3FF"))
                    setContentPadding(dp(17), dp(16), dp(17), dp(16))
                    val summaryBox = LinearLayout(this@StudentResultsActivity).apply {
                        orientation = LinearLayout.VERTICAL
                    }
                    summaryBox.addView(TextView(this@StudentResultsActivity).apply {
                        text = "Overall average"
                        textSize = 13f
                        setTextColor(Color.parseColor("#6258C7"))
                    })
                    summaryBox.addView(TextView(this@StudentResultsActivity).apply {
                        text = "${"%.1f".format(Locale.getDefault(), average)}%"
                        textSize = 29f
                        setTypeface(typeface, android.graphics.Typeface.BOLD)
                        setTextColor(Color.parseColor("#4338CA"))
                    })
                    summaryBox.addView(TextView(this@StudentResultsActivity).apply {
                        text = "Passed: $passed    Needs improvement: $failed"
                        textSize = 14f
                        setTextColor(Color.parseColor("#454B60"))
                        setPadding(0, dp(5), 0, 0)
                    })
                    addView(summaryBox)
                }
                content.addView(summary, LinearLayout.LayoutParams(-1, -2).apply {
                    setMargins(0, 0, 0, dp(16))
                })

                rows.forEachIndexed { index, result ->
                    val subject = result["subject"]?.toString()?.takeIf { it.isNotBlank() } ?: "Subject"
                    val percentage = number(result["percentage"])
                    val previous = rows.drop(index + 1).firstOrNull {
                        it["subject"]?.toString().equals(subject, true)
                    }
                    val previousPercentage = previous?.let { number(it["percentage"]) }
                    val trendText = previousPercentage?.let {
                        val change = percentage - it
                        when {
                            change > 0.05 -> "↑ Improved ${"%.1f".format(Locale.getDefault(), change)} percentage points"
                            change < -0.05 -> "↓ Dropped ${"%.1f".format(Locale.getDefault(), kotlin.math.abs(change))} percentage points"
                            else -> "No change from previous result"
                        }
                    } ?: "First recorded result for this subject"
                    val isPass = result["result"] == "PASS"
                    val card = MaterialCardView(this).apply {
                        radius = dp(18).toFloat()
                        cardElevation = dp(1).toFloat()
                        strokeWidth = dp(1)
                        strokeColor = Color.parseColor("#E8EAF3")
                        setCardBackgroundColor(Color.WHITE)
                        setContentPadding(dp(15), dp(14), dp(15), dp(14))
                        val details = LinearLayout(this@StudentResultsActivity).apply {
                            orientation = LinearLayout.VERTICAL
                        }
                        details.addView(TextView(this@StudentResultsActivity).apply {
                            text = result["exam"]?.toString()?.ifBlank { "School Exam" } ?: "School Exam"
                            textSize = 17f
                            setTypeface(typeface, android.graphics.Typeface.BOLD)
                            setTextColor(Color.parseColor("#20243A"))
                        })
                        details.addView(TextView(this@StudentResultsActivity).apply {
                            text = subject
                            textSize = 14f
                            setTextColor(Color.parseColor("#6258C7"))
                            setPadding(0, dp(3), 0, dp(7))
                        })
                        details.addView(TextView(this@StudentResultsActivity).apply {
                            text = "${result["obtained"] ?: "—"} / ${result["total"] ?: "—"} marks"
                            textSize = 15f
                            setTextColor(Color.parseColor("#454B60"))
                        })
                        details.addView(TextView(this@StudentResultsActivity).apply {
                            text = "${"%.2f".format(Locale.getDefault(), percentage)}%  •  Grade ${result["grade"] ?: "—"}"
                            textSize = 15f
                            setTypeface(typeface, android.graphics.Typeface.BOLD)
                            setTextColor(Color.parseColor("#20243A"))
                            setPadding(0, dp(4), 0, dp(3))
                        })
                        details.addView(TextView(this@StudentResultsActivity).apply {
                            text = if (isPass) "PASS" else "NEEDS IMPROVEMENT"
                            textSize = 12f
                            setTypeface(typeface, android.graphics.Typeface.BOLD)
                            setTextColor(Color.parseColor(if (isPass) "#157347" else "#B42318"))
                        })
                        details.addView(TextView(this@StudentResultsActivity).apply {
                            text = trendText
                            textSize = 12f
                            setTextColor(Color.parseColor("#687086"))
                            setPadding(0, dp(7), 0, dp(2))
                        })
                        details.addView(TextView(this@StudentResultsActivity).apply {
                            text = "Published: ${dateLabel(result["createdAt"])}"
                            textSize = 11f
                            setTextColor(Color.parseColor("#858B9B"))
                        })
                        addView(details)
                    }
                    content.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
                        setMargins(0, 0, 0, dp(11))
                    })
                }
            }, { error ->
                refresh.isEnabled = true
                refresh.text = "Try Again"
                status.text = "Could not load published results"
                content.removeAllViews()
                content.addView(TextView(this).apply {
                    text = error.ifBlank { "Unable to load results. Please check your connection and retry." }
                    textSize = 15f
                    setTextColor(Color.parseColor("#B42318"))
                    setPadding(0, dp(12), 0, dp(12))
                })
            })
        }
        refresh.setOnClickListener { load() }
        load()
    }
}
