package com.edunexa.app

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.LinearLayout
import android.graphics.Color
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class SchoolActivity : EduActivity() {
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private lateinit var schoolName: TextView
    private lateinit var schoolStatus: TextView
    private lateinit var schoolMeta: TextView
    private lateinit var studentCount: TextView
    private lateinit var requestCount: TextView
    private lateinit var publishedResultCount: TextView
    private lateinit var publishedNoticeCount: TextView
    private lateinit var attendanceSummary: TextView
    private lateinit var recentResultsContainer: LinearLayout
    private lateinit var dashboardHint: TextView
    private lateinit var serviceButtons: List<Button>
    private lateinit var dashboardRefresh: Button
    private var verificationGeneration = 0
    private var firstResume = true

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(R.layout.activity_school)
        schoolName = findViewById(R.id.schoolName)
        schoolStatus = findViewById(R.id.schoolStatus)
        schoolMeta = findViewById(R.id.schoolMeta)
        studentCount = findViewById(R.id.studentCount)
        requestCount = findViewById(R.id.requestCount)
        publishedResultCount = findViewById(R.id.publishedResultCount)
        publishedNoticeCount = findViewById(R.id.publishedNoticeCount)
        attendanceSummary = findViewById(R.id.attendanceSummary)
        recentResultsContainer = findViewById(R.id.recentResultsContainer)
        dashboardHint = findViewById(R.id.dashboardHint)
        serviceButtons = listOf(
            findViewById(R.id.studentsBtn), findViewById(R.id.resultsBtn),
            findViewById(R.id.mcqBtn), findViewById(R.id.attendanceBtn),
            findViewById(R.id.announcementBtn), findViewById(R.id.qrBtn),
            findViewById(R.id.toolsBtn), findViewById(R.id.chatBtn)
        )
        serviceButtons.forEach { it.isEnabled = false }
        dashboardRefresh = findViewById(R.id.dashboardRefreshBtn)
        dashboardRefresh.setOnClickListener { verifySchool() }
        findViewById<Button>(R.id.studentsBtn).setOnClickListener { open(StudentManagementActivity::class.java) }
        findViewById<Button>(R.id.resultsBtn).setOnClickListener { open(PublishResultActivity::class.java) }
        findViewById<Button>(R.id.mcqBtn).apply {
            text = if (BuildConfig.HOSTED_SERVICES_ENABLED) "Publish MCQ Test" else "Practice Quizzes"
            setOnClickListener { open(if (BuildConfig.HOSTED_SERVICES_ENABLED) PublishMcqActivity::class.java else PracticeActivity::class.java) }
        }
        findViewById<Button>(R.id.attendanceBtn).setOnClickListener { open(AttendanceActivity::class.java) }
        findViewById<Button>(R.id.announcementBtn).setOnClickListener { open(PublishNoticeActivity::class.java) }
        findViewById<Button>(R.id.qrBtn).setOnClickListener { open(QrCenterActivity::class.java) }
        findViewById<Button>(R.id.chatBtn).setOnClickListener { open(ChatActivity::class.java) }
        findViewById<Button>(R.id.toolsBtn).setOnClickListener { open(ToolsActivity::class.java) }
        findViewById<Button>(R.id.logoutBtn).setOnClickListener { Session.logout(this@SchoolActivity) }
        verifySchool()
    }

    override fun onResume() {
        super.onResume()
        // onCreate already starts the first verification; avoid duplicating it
        // immediately when Android delivers the initial onResume callback.
        if (firstResume) {
            firstResume = false
            return
        }
        if (::schoolStatus.isInitialized && auth.currentUser != null) verifySchool()
    }

    private fun open(c: Class<*>) = startActivity(Intent(this, c))

    private fun lockForApproval() {
        serviceButtons.forEach { it.isEnabled = false }
        findViewById<Button>(R.id.toolsBtn).isEnabled = true
        schoolStatus.text = "Administrator verification required"
        dashboardHint.text = "Ask the EduNexa administrator to verify this school."
    }

    private fun finishRefresh(generation: Int) {
        if (generation == verificationGeneration) {
            dashboardRefresh.isEnabled = true
            dashboardRefresh.text = "Refresh Dashboard"
        }
    }

    private fun verifySchool() {
        val uid = auth.currentUser?.uid ?: return goAuth()
        val generation = ++verificationGeneration
        dashboardRefresh.isEnabled = false
        dashboardRefresh.text = "Checking…"
        schoolStatus.text = "Checking school approval…"
        dashboardHint.text = "Verifying secure school access…"
        db.collection("users").document(uid).get().addOnSuccessListener { profile ->
            if (generation != verificationGeneration) return@addOnSuccessListener
            if (profile.getString("role") != "school" || profile.getBoolean("schoolApproved") != true) {
                lockForApproval()
                finishRefresh(generation)
                Toast.makeText(this, "School services require admin approval", Toast.LENGTH_LONG).show()
                return@addOnSuccessListener
            }
            db.collection("schoolApprovals").document(uid).get().addOnSuccessListener { approval ->
                if (generation != verificationGeneration) return@addOnSuccessListener
                if (approval.getBoolean("approved") != true) {
                    lockForApproval()
                    finishRefresh(generation)
                    return@addOnSuccessListener
                }
                schoolName.text = profile.getString("schoolName") ?: profile.getString("name") ?: "EduNexa School"
                schoolStatus.text = "✓ Admin Verified School"
                schoolMeta.text = listOf(profile.getString("address").orEmpty(), profile.getString("contactNumber").orEmpty())
                    .filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "EduNexa School Account" }
                dashboardHint.text = "Manage connected students, publish results and notices, and record attendance from your school workspace."
                serviceButtons.forEach { it.isEnabled = true }
                loadDashboardCounts(uid, generation)
            }.addOnFailureListener {
                if (generation == verificationGeneration) {
                    lockForApproval()
                    finishRefresh(generation)
                    Toast.makeText(this, it.message ?: "Could not check school approval", Toast.LENGTH_LONG).show()
                }
            }
        }.addOnFailureListener {
            if (generation == verificationGeneration) {
                lockForApproval()
                finishRefresh(generation)
                Toast.makeText(this, it.message ?: "Could not load school account", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun loadDashboardCounts(uid: String, generation: Int) {
        studentCount.text = "…"
        requestCount.text = "…"
        publishedResultCount.text = "…"
        publishedNoticeCount.text = "…"
        attendanceSummary.text = "Loading attendance summary…"
        var finished = 0
        fun countFinished() {
            if (generation != verificationGeneration) return
            finished++
            if (finished == 5) finishRefresh(generation)
        }
        db.collection("memberships").whereEqualTo("role", "student")
            .whereEqualTo("schoolId", uid).whereEqualTo("active", true).get()
            .addOnSuccessListener {
                if (generation == verificationGeneration) studentCount.text = it.size().toString()
                countFinished()
            }.addOnFailureListener {
                if (generation == verificationGeneration) studentCount.text = "—"
                countFinished()
            }
        db.collection("schoolJoinRequests").whereEqualTo("schoolId", uid)
            .whereEqualTo("status", "pending").get()
            .addOnSuccessListener {
                if (generation == verificationGeneration) requestCount.text = it.size().toString()
                countFinished()
            }.addOnFailureListener {
                if (generation == verificationGeneration) requestCount.text = "—"
                countFinished()
            }
        db.collection("attendance").whereEqualTo("schoolId", uid).get()
            .addOnSuccessListener { snapshot ->
                if (generation == verificationGeneration) {
                    val records = snapshot.documents
                    val present = records.count { it.getBoolean("present") == true }
                    val absent = records.count { it.getBoolean("present") == false }
                    val recorded = present + absent
                    val percentage = if (recorded == 0) 0.0 else present * 100.0 / recorded
                    attendanceSummary.text = if (recorded == 0) {
                        "No attendance records yet."
                    } else {
                        "Recorded: $recorded  •  Present: $present  •  Absent: $absent\nAttendance rate: ${String.format(java.util.Locale.US, "%.1f", percentage)}%"
                    }
                }
                countFinished()
            }.addOnFailureListener {
                if (generation == verificationGeneration) attendanceSummary.text = "Attendance summary could not be loaded."
                countFinished()
            }
        db.collection("notices").whereEqualTo("schoolId", uid).get()
            .addOnSuccessListener { snapshot ->
                if (generation == verificationGeneration) publishedNoticeCount.text = snapshot.size().toString()
                countFinished()
            }.addOnFailureListener {
                if (generation == verificationGeneration) publishedNoticeCount.text = "—"
                countFinished()
            }
        db.collection("schoolResults").whereEqualTo("schoolId", uid)
            .whereEqualTo("published", true).get()
            .addOnSuccessListener { snapshot ->
                if (generation == verificationGeneration) {
                    val results = snapshot.documents.sortedByDescending { it.getLong("createdAt") ?: 0L }
                    publishedResultCount.text = results.size.toString()
                    showRecentResults(results)
                }
                countFinished()
            }.addOnFailureListener {
                if (generation == verificationGeneration) {
                    publishedResultCount.text = "—"
                    recentResultsContainer.removeAllViews()
                    addDashboardLine("Recent results could not be loaded. Refresh to try again.")
                }
                countFinished()
            }
    }


    private fun showRecentResults(results: List<com.google.firebase.firestore.DocumentSnapshot>) {
        recentResultsContainer.removeAllViews()
        val examGroups = results.map { it.getString("exam").orEmpty() }
            .filter { it.isNotBlank() }.distinct()
        addDashboardLine("Exam summary: ${examGroups.size} exam(s) | ${results.size} subject result(s)")
        if (results.isEmpty()) {
            addDashboardLine("No results have been published yet.")
            return
        }
        results.take(5).forEach { result ->
            val exam = result.getString("exam")?.ifBlank { null } ?: "Exam"
            val subject = result.getString("subject")?.ifBlank { null } ?: "Subject"
            val student = result.getString("studentName")?.ifBlank { null } ?: "Student"
            val obtained = result.get("obtained")?.toString() ?: "—"
            val total = result.get("total")?.toString() ?: "—"
            val percentage = (result.get("percentage") as? Number)?.toDouble()
                ?.let { String.format(java.util.Locale.US, "%.1f%%", it) } ?: "—"
            val status = result.getString("result") ?: "Published"
            addDashboardLine("$exam | $subject | $student | $obtained/$total | $percentage | $status")
        }
        if (results.size > 5) addDashboardLine("Showing 5 of ${results.size} published subject results.")
    }

    private fun addDashboardLine(message: String) {
        recentResultsContainer.addView(TextView(this).apply {
            text = message
            textSize = 13f
            setTextColor(Color.parseColor("#454B60"))
            setPadding(0, dp(7), 0, dp(7))
        })
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun goAuth() {
        startActivity(Intent(this, AuthActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }
}
