package com.edunexa.app

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.edunexa.app.data.NoticeRepository
import com.google.android.material.card.MaterialCardView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NoticeActivity : EduActivity() {
    private val repo = NoticeRepository()
    private lateinit var list: LinearLayout
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var refresh: Button

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_notice)
        list = findViewById(R.id.noticeList)
        status = findViewById(R.id.noticeStatus)
        progress = findViewById(R.id.noticeProgress)
        refresh = findViewById(R.id.noticeRefreshBtn)
        refresh.setOnClickListener { loadNotices() }
        loadNotices()
    }

    private fun loadNotices() {
        refresh.isEnabled = false
        progress.visibility = View.VISIBLE
        status.text = "Loading notices…"
        list.removeAllViews()
        repo.studentNotices({ notices ->
            progress.visibility = View.GONE
            refresh.isEnabled = true
            status.text = if (notices.isEmpty()) "No notices yet. Tap Refresh to check again." else "Showing ${notices.size} latest notice(s)"
            notices.forEach { n ->
                val important = n["important"] == true
                val title = n["title"]?.toString()?.ifBlank { "School Notice" } ?: "School Notice"
                val message = n["message"]?.toString().orEmpty()
                val target = n["targetClass"]?.toString().orEmpty()
                val createdAt = (n["createdAt"] as? Number)?.toLong()
                val date = createdAt?.let {
                    SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(it))
                } ?: "Date not available"

                val card = MaterialCardView(this).apply {
                    radius = dp(18).toFloat()
                    cardElevation = dp(3).toFloat()
                    setCardBackgroundColor(Color.WHITE)
                    setContentPadding(dp(18), dp(16), dp(18), dp(16))
                }
                val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                if (important) {
                    content.addView(TextView(this).apply {
                        text = "IMPORTANT NOTICE"
                        textSize = 11f
                        setTextColor(Color.rgb(190, 55, 55))
                    })
                }
                content.addView(TextView(this).apply {
                    text = title
                    textSize = 18f
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    setTextColor(Color.rgb(35, 42, 69))
                })
                content.addView(TextView(this).apply {
                    text = message
                    textSize = 15f
                    setTextColor(Color.rgb(65, 70, 88))
                    setPadding(0, dp(10), 0, dp(10))
                })
                content.addView(TextView(this).apply {
                    text = (if (target.isNotBlank()) "Class: $target  •  " else "All classes  •  ") + date
                    textSize = 12f
                    setTextColor(Color.rgb(112, 119, 139))
                })
                card.addView(content)
                val lp = LinearLayout.LayoutParams(-1, -2)
                lp.setMargins(0, 0, 0, dp(12))
                list.addView(card, lp)
            }
        }, { error ->
            progress.visibility = View.GONE
            refresh.isEnabled = true
            status.text = error
        })
    }
}
