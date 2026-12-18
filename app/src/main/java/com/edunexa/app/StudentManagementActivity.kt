package com.edunexa.app

import android.graphics.Color
import android.os.Bundle
import android.widget.*
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class StudentManagementActivity : EduActivity() {
    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var listContainer: LinearLayout
    private var loadGeneration = 0

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(24))
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        })

        root.addView(TextView(this).apply {
            text = "School Members"
            textSize = 27f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.parseColor("#20243A"))
        })
        status = TextView(this).apply {
            text = "Loading students and requests…"
            textSize = 14f
            setTextColor(Color.parseColor("#646B80"))
            setPadding(0, dp(8), 0, dp(14))
        }
        root.addView(status)
        root.addView(Button(this).apply {
            text = "Refresh Members"
            isAllCaps = false
            setOnClickListener { load() }
        }, LinearLayout.LayoutParams(-1, dp(48)).apply {
            setMargins(0, 0, 0, dp(12))
        })
        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listContainer)
        load()
    }

    private fun heading(title: String) {
        listContainer.addView(TextView(this).apply {
            text = title
            textSize = 19f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.parseColor("#20243A"))
            setPadding(0, dp(10), 0, dp(8))
        })
    }

    private fun info(message: String) {
        listContainer.addView(TextView(this).apply {
            text = message
            textSize = 14f
            setTextColor(Color.parseColor("#646B80"))
            setPadding(dp(4), dp(8), dp(4), dp(12))
        })
    }

    private fun memberCard(
        title: String,
        body: String,
        action: Pair<String, () -> Unit>? = null,
        secondaryAction: Pair<String, () -> Unit>? = null
    ) {
        val card = MaterialCardView(this).apply {
            radius = dp(18).toFloat()
            cardElevation = dp(2).toFloat()
            setCardBackgroundColor(Color.WHITE)
            setContentPadding(dp(16), dp(16), dp(16), dp(16))
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(TextView(this).apply {
            text = title
            textSize = 17f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.parseColor("#20243A"))
        })
        box.addView(TextView(this).apply {
            text = body
            textSize = 14f
            setTextColor(Color.parseColor("#646B80"))
            setPadding(0, dp(5), 0, if (action == null && secondaryAction == null) 0 else dp(8))
        })
        listOfNotNull(action, secondaryAction).forEach { (label, callback) ->
            val button = Button(this).apply {
                text = label
                isAllCaps = false
                setOnClickListener {
                    isEnabled = false
                    callback()
                }
            }
            box.addView(button, LinearLayout.LayoutParams(-1, dp(48)).apply {
                setMargins(0, dp(4), 0, 0)
            })
        }
        card.addView(box)
        listContainer.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(0, 0, 0, dp(10))
        })
    }

    private fun load() {
        val schoolId = auth.currentUser?.uid
        if (schoolId.isNullOrBlank()) {
            status.text = "Please sign in again to manage school members."
            listContainer.removeAllViews()
            return
        }

        val generation = ++loadGeneration
        listContainer.removeAllViews()
        status.text = "Loading pending requests and connected members…"

        db.collection("schoolJoinRequests")
            .whereEqualTo("schoolId", schoolId)
            .whereEqualTo("status", "pending")
            .get()
            .addOnSuccessListener { requests ->
                if (generation != loadGeneration) return@addOnSuccessListener
                heading("Pending Requests (${requests.size()})")
                if (requests.isEmpty) {
                    info("No pending school requests right now.")
                } else {
                    requests.documents.forEach { request ->
                        val studentId = request.getString("studentId").orEmpty()
                        val name = request.getString("studentName")?.ifBlank { null } ?: "Student"
                        val role = request.getString("memberRole")?.ifBlank { null } ?: "student"
                        val body = buildString {
                            append(request.getString("studentEmail").orEmpty())
                            append("\\nRole: $role")
                            append("\\nClass: ${request.getString("className")?.ifBlank { null } ?: "—"}")
                            append("\\nRequested code: ${request.getString("schoolCode")?.ifBlank { null } ?: "—"}")
                        }
                        if (studentId.isBlank()) {
                            memberCard(name, "$body\\nThis request is missing a student account ID and cannot be reviewed.")
                        } else {
                            memberCard(
                                name, body,
                                "✓ Approve Member" to { review(studentId, true, generation) },
                                "Reject Request" to { review(studentId, false, generation) }
                            )
                        }
                    }
                }
                loadConnected(schoolId, requests.size(), false, generation)
            }
            .addOnFailureListener { error ->
                if (generation != loadGeneration) return@addOnFailureListener
                heading("Pending Requests")
                info("Could not load pending requests: ${error.localizedMessage ?: "Please retry."}")
                loadConnected(schoolId, 0, true, generation)
            }
    }

    private fun loadConnected(
        schoolId: String,
        pendingCount: Int,
        pendingLoadFailed: Boolean,
        generation: Int
    ) {
        db.collection("memberships")
            .whereEqualTo("schoolId", schoolId)
            .whereEqualTo("active", true)
            .get()
            .addOnSuccessListener { memberships ->
                if (generation != loadGeneration) return@addOnSuccessListener
                val rows = memberships.documents.filter {
                    it.getString("role") in listOf("student", "teacher")
                }
                status.text = if (pendingLoadFailed) {
                    "${rows.size} connected • Pending requests unavailable"
                } else {
                    "${rows.size} connected • $pendingCount pending"
                }
                heading("Connected Members (${rows.size})")
                if (rows.isEmpty()) {
                    info("No connected students or teachers yet.")
                    return@addOnSuccessListener
                }

                rows.forEach { membership ->
                    val memberId = membership.getString("uid").orEmpty()
                    if (memberId.isBlank()) return@forEach
                    db.collection("users").document(memberId).get()
                        .addOnSuccessListener { profile ->
                            if (generation != loadGeneration) return@addOnSuccessListener
                            if (!profile.exists() ||
                                profile.getString("schoolId") != schoolId ||
                                profile.getString("schoolJoinStatus") != "connected"
                            ) return@addOnSuccessListener

                            val role = membership.getString("role") ?: "student"
                            val name = profile.getString("name")?.ifBlank { null } ?: "Member"
                            val body = "${profile.getString("email").orEmpty()}\\nRole: $role\\nClass: ${profile.getString("className")?.ifBlank { null } ?: "Not set"}\\nSchool Code: ${profile.getString("schoolCode")?.ifBlank { null } ?: "—"}"
                            memberCard(name, body, "Disconnect Member" to {
                                androidx.appcompat.app.AlertDialog.Builder(this)
                                    .setTitle("Disconnect member?")
                                    .setMessage("This will remove $name from your school.")
                                    .setNegativeButton("Cancel") { _, _ -> load() }
                                    .setPositiveButton("Disconnect") { _, _ ->
                                        disconnect(memberId, name, generation)
                                    }
                                    .show()
                            })
                        }
                        .addOnFailureListener { error ->
                            if (generation == loadGeneration) {
                                info("Could not load one member profile: ${error.localizedMessage ?: "Unknown error"}")
                            }
                        }
                }
            }
            .addOnFailureListener { error ->
                if (generation != loadGeneration) return@addOnFailureListener
                status.text = error.localizedMessage ?: "Could not load connected members."
                heading("Connected Members")
                info("Please refresh and try again.")
            }
    }

    private fun review(studentId: String, approve: Boolean, generation: Int) {
        status.text = if (approve) "Approving member…" else "Rejecting request…"
        val workflows = com.edunexa.app.data.SchoolWorkflowRepository()
        workflows.review(studentId, approve) { ok, message ->
            if (generation != loadGeneration) return@review
            if (ok) {
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                load()
            } else {
                androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(if (approve) "Member could not be approved" else "Request could not be rejected")
                    .setMessage(message)
                    .setPositiveButton("OK", null)
                    .show()
                load()
            }
        }
    }

    private fun disconnect(memberId: String, name: String, generation: Int) {
        status.text = "Disconnecting $name…"
        com.edunexa.app.data.SchoolWorkflowRepository().disconnect(memberId) { ok, message ->
            if (generation != loadGeneration) return@disconnect
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            load()
        }
    }
}
