package com.jarbuilder.app

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.Typeface
import java.util.zip.ZipFile
import java.io.File
import java.io.FileOutputStream

class MainActivity : Activity() {
    private lateinit var logView: TextView
    private var dark = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
        log("JarBuilder 0.1.0 готов. Выберите JAR для просмотра или ZIP проекта.")
    }

    private fun render() {
        val bg = if (dark) 0xFF111318.toInt() else 0xFFF4F5F7.toInt()
        val fg = if (dark) 0xFFF2F3F5.toInt() else 0xFF17191D.toInt()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 28, 22, 18)
            setBackgroundColor(bg)
        }
        content.addView(TextView(this).apply {
            text = "JarBuilder"; textSize = 30f
            setTypeface(null, Typeface.BOLD); setTextColor(fg)
        })
        content.addView(TextView(this).apply {
            text = "Сборка Java-проектов на Android"; textSize = 14f
            setTextColor(if (dark) 0xFFADB4C0.toInt() else 0xFF555B66.toInt())
            setPadding(0, 4, 0, 22)
        })
        content.addView(actionButton("Выбрать JAR — просмотр содержимого") { pick(1) })
        content.addView(actionButton("Выбрать ZIP проекта") { pick(2) })
        content.addView(actionButton("Тема: ${if (dark) "тёмная" else "светлая"}") { dark = !dark; render() })
        content.addView(TextView(this).apply {
            text = "Журнал"; textSize = 18f
            setTypeface(null, Typeface.BOLD); setTextColor(fg)
            setPadding(0, 22, 0, 8)
        })
        logView = TextView(this).apply {
            textSize = 13f; setTextColor(fg); setTextIsSelectable(true)
            setPadding(12, 12, 12, 12)
            setBackgroundColor(if (dark) 0xFF20242C.toInt() else 0xFFE3E6EB.toInt())
            text = "Ожидание действий…"
        }
        content.addView(logView)
        content.addView(TextView(this).apply {
            text = "\nВерсия 0.1.0 • Android 10+\nGradle-сборка и облачная интеграция будут подключаться поэтапно."
            textSize = 12f
            setTextColor(if (dark) 0xFF929AA7.toInt() else 0xFF666D78.toInt())
        })
        val scroll = ScrollView(this)
        scroll.addView(content)
        setContentView(scroll)
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; isAllCaps = false; setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8 }
    }

    private fun pick(request: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/java-archive", "application/zip", "application/octet-stream"))
        }
        startActivityForResult(intent, request)
    }

    @Deprecated("Deprecated API retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        if (requestCode == 1) inspectArchive(uri)
        if (requestCode == 2) log("Выбран проект: ${queryName(uri)}\nZIP доступен приложению. Полноценный Gradle build engine ещё не подключён.")
    }

    private fun queryName(uri: Uri): String =
        contentResolver.query(uri, null, null, null, null)?.use { c ->
            val i = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && i >= 0) c.getString(i) else uri.lastPathSegment ?: "файл"
        } ?: (uri.lastPathSegment ?: "файл")

    private fun inspectArchive(uri: Uri) {
        try {
            val temp = File(cacheDir, "inspect-${System.currentTimeMillis()}.jar")
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temp).use { output -> input.copyTo(output) }
            } ?: error("Не удалось открыть файл")
            val entries = ZipFile(temp).use { zip ->
                val e = zip.entries()
                val list = mutableListOf<String>()
                while (e.hasMoreElements() && list.size < 250) {
                    val item = e.nextElement()
                    list.add((if (item.isDirectory) "[DIR] " else "[FILE] ") + item.name)
                }
                list
            }
            log("Архив: ${queryName(uri)}\nЭлементов показано: ${entries.size}\n\n" + entries.joinToString("\n"))
            temp.delete()
        } catch (e: Exception) {
            log("Ошибка чтения архива: ${e.message}")
        }
    }

    private fun log(message: String) {
        if (::logView.isInitialized) logView.text = message
    }
}
