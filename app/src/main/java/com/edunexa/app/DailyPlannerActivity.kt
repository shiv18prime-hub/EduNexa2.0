package com.edunexa.app

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.Gravity
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

class DailyPlannerActivity : EduActivity() {
    private data class Task(val id: String, val title: String, val dueAt: Long, val done: Boolean)

    private val ui by lazy { StudyUi(this) }
    private val prefs by lazy {
        getSharedPreferences("study-planner-${FirebaseAuth.getInstance().currentUser?.uid ?: "guest"}", MODE_PRIVATE)
    }
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        render()
    }

    private fun loadTasks(): List<Task> = runCatching {
        val data = JSONArray(prefs.getString("tasks", "[]"))
        (0 until data.length()).map { index ->
            val item = data.getJSONObject(index)
            Task(item.getString("id"), item.getString("title"), item.getLong("dueAt"), item.optBoolean("done"))
        }
    }.getOrDefault(emptyList())

    private fun saveTasks(tasks: List<Task>) {
        val data = JSONArray()
        tasks.forEach { task ->
            data.put(JSONObject().put("id", task.id).put("title", task.title).put("dueAt", task.dueAt).put("done", task.done))
        }
        prefs.edit().putString("tasks", data.toString()).apply()
    }

    private fun render() {
        val root = ui.screen("Daily Study Planner", "Plan your subjects, homework and revision one day at a time.") { finish() }
        val tasks = loadTasks().sortedWith(compareBy<Task> { it.done }.thenBy { it.dueAt })
        val completed = tasks.count { it.done }
        val summary = ui.panel(root)
        summary.addView(ui.text("YOUR PROGRESS", 11f, true, "#6258C7"))
        summary.addView(ui.text("$completed of ${tasks.size} tasks completed", 22f, true, "#4338CA"))
        summary.addView(ui.text("Your plan is saved on this device and stays available offline.", 13f, color = "#667085"))
        ui.button(root, "+ Add a study task") { addTask() }

        root.addView(ui.text("My study plan", 21f, true))
        if (tasks.isEmpty()) {
            val empty = ui.panel(root)
            empty.addView(ui.text("No tasks yet", 18f, true))
            empty.addView(ui.text("Add your first subject, homework or revision task to start planning.", 14f, color = "#667085"))
        } else {
            tasks.forEach { task ->
                val card = ui.panel(root)
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val check = CheckBox(this).apply {
                    text = task.title
                    textSize = 16f
                    isChecked = task.done
                    setTextColor(android.graphics.Color.parseColor(if (task.done) "#7B8497" else "#17213D"))
                    if (task.done) paintFlags = paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                    setOnCheckedChangeListener { _, checked ->
                        saveTasks(loadTasks().map { if (it.id == task.id) it.copy(done = checked) else it })
                        render()
                    }
                }
                row.addView(check, LinearLayout.LayoutParams(0, -2, 1f))
                val remove = TextView(this).apply {
                    text = "Delete"
                    textSize = 13f
                    setTextColor(android.graphics.Color.parseColor("#B42318"))
                    setPadding(ui.dp(10), ui.dp(12), ui.dp(4), ui.dp(12))
                    setOnClickListener {
                        AlertDialog.Builder(this@DailyPlannerActivity)
                            .setTitle("Delete this task?")
                            .setMessage(task.title)
                            .setNegativeButton("Cancel", null)
                            .setPositiveButton("Delete") { _, _ ->
                                saveTasks(loadTasks().filterNot { it.id == task.id })
                                render()
                            }.show()
                    }
                }
                row.addView(remove)
                card.addView(row)
                card.addView(ui.text("Due: ${dateFormat.format(Date(task.dueAt))}", 12f, color = "#667085"))
            }
        }
        ui.button(root, "Clear completed tasks") {
            val remaining = loadTasks().filterNot { it.done }
            saveTasks(remaining)
            render()
        }
        root.addView(ui.text("Tip: Break large chapters into small tasks you can finish each day.", 12f, color = "#667085"))
    }

    private fun addTask() {
        val input = EditText(this).apply {
            hint = "e.g. Revise Mathematics chapter 2"
            textSize = 16f
            maxLines = 2
            setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12))
        }
        val today = Calendar.getInstance()
        var dueAt = today.timeInMillis
        val dateButton = android.widget.Button(this).apply {
            text = "Due date: ${dateFormat.format(Date(dueAt))}"
            isAllCaps = false
            setOnClickListener {
                val selected = Calendar.getInstance().apply { timeInMillis = dueAt }
                DatePickerDialog(this@DailyPlannerActivity, { _, year, month, day ->
                    selected.set(year, month, day, 12, 0, 0)
                    selected.set(Calendar.MILLISECOND, 0)
                    dueAt = selected.timeInMillis
                    text = "Due date: ${dateFormat.format(Date(dueAt))}"
                }, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH)).show()
            }
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0)
            addView(input)
            addView(dateButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = ui.dp(8) })
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Add study task")
            .setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val title = input.text.toString().trim()
                if (title.length !in 2..100) {
                    input.error = "Enter 2–100 characters"
                    return@setOnClickListener
                }
                saveTasks(loadTasks() + Task(UUID.randomUUID().toString(), title, dueAt, false))
                dialog.dismiss()
                render()
            }
        }
        dialog.show()
    }
}
