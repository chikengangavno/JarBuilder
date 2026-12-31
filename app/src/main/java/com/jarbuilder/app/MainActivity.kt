package com.jarbuilder.app

import android.app.Activity
import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

class MainActivity : Activity() {
    private var dark = true
    private var selectedProject = "Проект не выбран"
    private lateinit var root: LinearLayout
    private lateinit var logView: TextView

    private val bg get() = if (dark) Color.rgb(15, 18, 24) else Color.rgb(245, 246, 248)
    private val panel get() = if (dark) Color.rgb(25, 30, 39) else Color.WHITE
    private val panel2 get() = if (dark) Color.rgb(34, 41, 52) else Color.rgb(235, 238, 242)
    private val fg get() = if (dark) Color.rgb(241, 244, 248) else Color.rgb(26, 31, 39)
    private val muted get() = if (dark) Color.rgb(150, 160, 174) else Color.rgb(103, 112, 124)
    private val accent = Color.rgb(116, 190, 151)
    private val accentDark = Color.rgb(34, 73, 58)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
        log("Готово к работе. Выберите JAR для просмотра или ZIP Java-проекта.")
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(color: Int, radius: Int = 18): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun text(value: String, size: Float, color: Int = fg, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
        }

    private fun render() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(24))
            setBackgroundColor(bg)
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        brand.addView(text("JARBUILDER", 12f, accent, true))
        brand.addView(text("Рабочее пространство", 23f, fg, true).apply { setPadding(0, dp(3), 0, 0) })
        val theme = text(if (dark) "☼" else "☾", 22f, fg, true).apply {
            gravity = Gravity.CENTER
            background = shape(panel2, 15)
            setOnClickListener { dark = !dark; render() }
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        }
        top.addView(brand)
        top.addView(theme)
        root.addView(top)
        root.addView(text("Собирай Java-проекты без лишних шагов.", 14f, muted).apply { setPadding(0, dp(8), 0, dp(20)) })

        val status = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = shape(if (dark) Color.rgb(27, 49, 42) else Color.rgb(226, 242, 233), 14)
        }
        status.addView(View(this).apply { background = shape(accent, 20); layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)) })
        status.addView(text("  Локальный режим доступен", 13f, if (dark) Color.rgb(177, 224, 197) else Color.rgb(43, 104, 72), true))
        root.addView(status)

        root.addView(text("Быстрый старт", 18f, fg, true).apply { setPadding(0, dp(24), 0, dp(12)) })
        val projectCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = shape(panel, 20)
        }
        projectCard.addView(text("ТЕКУЩИЙ ПРОЕКТ", 11f, muted, true))
        projectCard.addView(text(selectedProject, 16f, fg, true).apply { setPadding(0, dp(7), 0, dp(4)) })
        projectCard.addView(text("ZIP-архив с исходниками Java / Gradle / Maven", 12f, muted))
        projectCard.addView(primaryButton("Выбрать ZIP проекта") { pick(2) }.apply { setPadding(0, dp(5), 0, 0) })
        root.addView(projectCard)

        root.addView(text("Инструменты", 18f, fg, true).apply { setPadding(0, dp(24), 0, dp(12)) })
        val tools = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        tools.addView(toolRow("01", "Просмотр JAR", "Классы, ресурсы и META-INF") { pick(1) })
        tools.addView(toolRow("02", "Сравнение JAR", "Скоро будет доступно", false) { Toast.makeText(this@MainActivity, "Сравнение добавим в следующем обновлении", Toast.LENGTH_SHORT).show() })
        tools.addView(toolRow("03", "История сборок", "Здесь появятся результаты проектов", false) { Toast.makeText(this@MainActivity, "История сборок ещё разрабатывается", Toast.LENGTH_SHORT).show() })
        root.addView(tools)

        root.addView(text("Журнал", 18f, fg, true).apply { setPadding(0, dp(24), 0, dp(12)) })
        logView = text("Ожидание действий…", 12f, muted).apply {
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = shape(panel2, 14)
            setTextIsSelectable(true)
        }
        root.addView(logView)
        root.addView(text("JARBUILDER  •  VERSION 0.2.0  •  ANDROID 10+", 10f, muted, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(4))
        })
        setContentView(scroll)
    }

    private fun primaryButton(label: String, action: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 14f
        setTextColor(Color.rgb(15, 35, 27))
        setTypeface(null, Typeface.BOLD)
        gravity = Gravity.CENTER
        background = shape(accent, 13)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        setOnClickListener { action() }
    }

    private fun toolRow(number: String, title: String, subtitle: String, active: Boolean = true, action: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = shape(panel, 16)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
            setOnClickListener { action() }
        }
        row.addView(text(number, 12f, accent, true).apply { gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)); background = shape(panel2, 10) })
        val labels = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f); setPadding(dp(12), 0, 0, 0) }
        labels.addView(text(title, 14f, fg, true))
        labels.addView(text(subtitle, 11f, muted).apply { setPadding(0, dp(3), 0, 0) })
        row.addView(labels)
        row.addView(text(if (active) "›" else "•", 22f, if (active) muted else accent))
        return row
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
        if (requestCode == 2) {
            selectedProject = queryName(uri)
            log("Выбран проект: $selectedProject\nАрхив доступен приложению. Gradle build engine подключается следующим этапом.")
            render()
            log("Выбран проект: $selectedProject\nАрхив доступен приложению. Gradle build engine подключается следующим этапом.")
        }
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
