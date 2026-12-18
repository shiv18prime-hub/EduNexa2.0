package com.edunexa.app
import android.os.Bundle
import android.widget.*
import java.text.SimpleDateFormat
import java.text.ParsePosition
import java.util.*
import com.edunexa.app.data.AttendanceRepository

class AttendanceActivity: EduActivity() {
    private val repo = AttendanceRepository()
    private var pendingMonthlyPdf: ByteArray? = null
    private val monthlyPdfRequest = 7412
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
        val monthTitle=TextView(this).apply { text="Monthly Attendance Report"; textSize=19f; setTypeface(typeface,android.graphics.Typeface.BOLD); setPadding(0,dp(22),0,dp(6)) }
        root.addView(monthTitle)
        val monthInput=EditText(this).apply { hint="Month YYYY-MM"; setText(SimpleDateFormat("yyyy-MM",Locale.US).format(Date())); inputType=android.text.InputType.TYPE_CLASS_DATETIME }
        root.addView(monthInput)
        val monthlyButton=Button(this).apply { text="Generate Monthly PDF"; isAllCaps=false }
        root.addView(monthlyButton)
        val monthlyStatus=TextView(this).apply { text="Choose a month to export its attendance report."; setPadding(0,dp(6),0,dp(8)) }
        root.addView(monthlyStatus)
        monthlyButton.setOnClickListener {
            val month=monthInput.text.toString().trim()
            if(!month.matches(Regex("\\d{4}-\\d{2}")) || month.substring(5,7).toIntOrNull() !in 1..12) {
                monthInput.error="Enter month as YYYY-MM"
                return@setOnClickListener
            }
            monthlyButton.isEnabled=false
            monthlyStatus.text="Preparing monthly report…"
            repo.schoolAttendance({ records ->
                val monthRecords=records.filter { it["date"]?.toString()?.startsWith(month)==true }
                    .sortedWith(compareBy({it["date"]?.toString().orEmpty()},{it["studentName"]?.toString().orEmpty()}))
                if(monthRecords.isEmpty()) {
                    monthlyStatus.text="No attendance records found for $month."
                    monthlyButton.isEnabled=true
                } else {
                    try {
                        val pdf=android.graphics.pdf.PdfDocument()
                        val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                        var pageNumber=1
                        var page=pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595,842,pageNumber).create())
                        var canvas=page.canvas
                        var y=48f
                        paint.textSize=20f; paint.isFakeBoldText=true
                        canvas.drawText("EduNexa - Monthly Attendance",40f,y,paint)
                        y+=30f; paint.textSize=13f; paint.isFakeBoldText=false
                        canvas.drawText("Month: $month",40f,y,paint)
                        val present=monthRecords.count { it["present"]==true }
                        val absent=monthRecords.count { it["present"]==false }
                        y+=24f
                        canvas.drawText("Records: ${monthRecords.size}   Present: $present   Absent: $absent",40f,y,paint)
                        y+=28f; paint.isFakeBoldText=true
                        canvas.drawText("Date",40f,y,paint); canvas.drawText("Student",150f,y,paint); canvas.drawText("Status",440f,y,paint)
                        paint.isFakeBoldText=false; y+=22f
                        monthRecords.forEach { record ->
                            if(y>800f) {
                                pdf.finishPage(page); pageNumber++
                                page=pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595,842,pageNumber).create())
                                canvas=page.canvas; y=48f
                                paint.isFakeBoldText=true
                                canvas.drawText("EduNexa - Monthly Attendance (continued)",40f,y,paint)
                                y+=28f; paint.isFakeBoldText=false
                            }
                            canvas.drawText(record["date"]?.toString().orEmpty(),40f,y,paint)
                            canvas.drawText(record["studentName"]?.toString().orEmpty().take(38),150f,y,paint)
                            canvas.drawText(if(record["present"]==true) "Present" else "Absent",440f,y,paint)
                            y+=20f
                        }
                        pdf.finishPage(page)
                        val output=java.io.ByteArrayOutputStream()
                        pdf.writeTo(output); pdf.close()
                        pendingMonthlyPdf=output.toByteArray()
                        val intent=android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply {
                            addCategory(android.content.Intent.CATEGORY_OPENABLE)
                            type="application/pdf"
                            putExtra(android.content.Intent.EXTRA_TITLE,"EduNexa_Attendance_$month.pdf")
                        }
                        monthlyStatus.text="Report ready: ${monthRecords.size} entries. Choose where to save the PDF."
                        monthlyButton.isEnabled=true
                        startActivityForResult(intent,monthlyPdfRequest)
                    } catch(e:Exception) {
                        monthlyStatus.text="Could not create PDF: ${e.localizedMessage}"
                        monthlyButton.isEnabled=true
                    }
                }
            }, { error -> monthlyStatus.text="Could not load monthly records: $error"; monthlyButton.isEnabled=true })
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
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:android.content.Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==monthlyPdfRequest && resultCode==RESULT_OK && data?.data!=null) {
            val bytes=pendingMonthlyPdf
            try {
                if(bytes==null) throw java.io.IOException("PDF data unavailable")
                contentResolver.openOutputStream(data.data!!)?.use { it.write(bytes) }
                    ?: throw java.io.IOException("Unable to open selected file")
                Toast.makeText(this,"Monthly attendance PDF saved successfully.",Toast.LENGTH_LONG).show()
            } catch(e:Exception) {
                Toast.makeText(this,"PDF save failed: ${e.localizedMessage}",Toast.LENGTH_LONG).show()
            } finally { pendingMonthlyPdf=null }
        } else if(requestCode==monthlyPdfRequest) { pendingMonthlyPdf=null }
    }
}
