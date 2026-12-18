package com.edunexa.app
import android.os.Bundle
import android.widget.*
import java.text.SimpleDateFormat
import java.text.ParsePosition
import java.util.*
import com.edunexa.app.data.AttendanceRepository

class AttendanceActivity: EduActivity() {
    private val repo = AttendanceRepository()
    private fun dp(v:Int) = (v * resources.displayMetrics.density).toInt()
    private fun validDate(value:String):Boolean {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        val input = value.trim()
        if (input.length != 10) return false
        val position = ParsePosition(0)
        val parsed = formatter.parse(input, position)
        return parsed != null && position.index == input.length
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(18),dp(18),dp(18),dp(18)) }
        setContentView(ScrollView(this).apply { addView(root) })
        root.addView(TextView(this).apply { text="Attendance"; textSize=27f; setTypeface(typeface,android.graphics.Typeface.BOLD) })
        val date = EditText(this).apply { hint="Date YYYY-MM-DD"; setText(SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date())); inputType=android.text.InputType.TYPE_CLASS_DATETIME }
        root.addView(date)
        val status = TextView(this).apply { text="Loading students…"; setPadding(0,dp(8),0,dp(12)) }
        root.addView(status)
        val reportTitle = TextView(this).apply { text="Date-wise Attendance Report"; textSize=19f; setTypeface(typeface,android.graphics.Typeface.BOLD); setPadding(0,dp(18),0,dp(6)) }
        root.addView(reportTitle)
        val reportButton = Button(this).apply { text="View Report for Selected Date"; isAllCaps=false }
        root.addView(reportButton)
        val reportSummary = TextView(this).apply { text="Select a date and tap View Report."; textSize=14f; setPadding(0,dp(8),0,dp(10)) }
        root.addView(reportSummary)
        val reportRows = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        root.addView(reportRows)
        reportButton.setOnClickListener {
            val selectedDate = date.text.toString().trim()
            if (!validDate(selectedDate)) {
                date.error="Enter a valid date (YYYY-MM-DD)"
                Toast.makeText(this,"Please enter a valid date",Toast.LENGTH_SHORT).show()
            } else {
                reportButton.isEnabled=false
                reportButton.text="Loading report…"
                repo.schoolAttendance({ records ->
                    reportButton.isEnabled=true
                    reportButton.text="View Report for Selected Date"
                    val dayRecords=records.filter { it["date"]?.toString()==selectedDate }
                    val present=dayRecords.count { it["present"]==true }
                    val absent=dayRecords.count { it["present"]==false }
                    reportSummary.text=if(dayRecords.isEmpty()) "No attendance recorded for $selectedDate."
                        else "$selectedDate  •  Total: ${dayRecords.size}  •  Present: $present  •  Absent: $absent"
                    reportRows.removeAllViews()
                    dayRecords.sortedBy { it["studentName"]?.toString().orEmpty() }.forEach { record ->
                        val name=record["studentName"]?.toString()?.ifBlank { null } ?: "Student"
                        val state=if(record["present"]==true) "Present" else "Absent"
                        reportRows.addView(TextView(this).apply {
                            text="$name  •  $state"
                            textSize=14f
                            setPadding(dp(10),dp(8),dp(10),dp(8))
                        })
                    }
                }, { error ->
                    reportButton.isEnabled=true
                    reportButton.text="View Report for Selected Date"
                    reportSummary.text="Could not load report: $error"
                    reportRows.removeAllViews()
                })
            }
        }
        repo.schoolStudents({ students ->
            status.text = if(students.isEmpty()) "No connected students" else "${students.size} student(s) • Tap Present or Absent"
            students.forEach { (id,name) ->
                val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; setPadding(dp(8),dp(8),dp(8),dp(8)) }
                row.addView(TextView(this).apply { text=name; textSize=16f },LinearLayout.LayoutParams(0,dp(52),1f))
                fun mark(present:Boolean) {
                    val day=date.text.toString().trim()
                    if(!validDate(day)){ date.error="Enter a valid date (YYYY-MM-DD)"; Toast.makeText(this,"Date is invalid. Example: 2026-11-23",Toast.LENGTH_SHORT).show(); return }
                    repo.save(id,name,day,present){ok,message->Toast.makeText(this,message,Toast.LENGTH_SHORT).show()}
                }
                row.addView(Button(this).apply { text="Present"; isAllCaps=false; setOnClickListener { mark(true) } })
                row.addView(Button(this).apply { text="Absent"; isAllCaps=false; setOnClickListener { mark(false) } })
                root.addView(row)
            }
        }, { error -> status.text=error })
    }
}
