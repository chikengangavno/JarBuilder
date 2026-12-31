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
import android.widget.EditText
import android.text.InputType
import android.app.AlertDialog
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile
import java.security.MessageDigest

class MainActivity : Activity() {
    private var dark = true
    private var selectedProject = "Проект не выбран"
    private lateinit var root: LinearLayout
    private lateinit var logView: TextView
    private var compareA: File? = null
    private var compareB: File? = null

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
        status.addView(text("  Анализ архивов доступен • сборка Gradle в разработке", 12f, if (dark) Color.rgb(177, 224, 197) else Color.rgb(43, 104, 72), true))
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
        tools.addView(toolRow("02", "Сравнение JAR", "Сравнить состав и содержимое двух архивов") { pick(3) })
        tools.addView(toolRow("03", "Выбрать второй JAR", "Для сравнения с первым архивом") { pick(4) })
        tools.addView(toolRow("04", "Проверка безопасности JAR", "Подозрительные пути, файлы и структура") { pick(5) })
        tools.addView(toolRow("05", "Облачная сборка GitHub", "Собрать публичный Gradle / Maven проект в JAR") { cloudBuildDialog() })
        tools.addView(toolRow("06", "История сборок", "Будет добавлена позже", false) { Toast.makeText(this@MainActivity, "История сборок ещё разрабатывается", Toast.LENGTH_SHORT).show() })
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

    private fun cloudBuildDialog() {
        val repoInput = EditText(this).apply {
            hint = "owner/repository"
            setSingleLine(true)
        }
        val refInput = EditText(this).apply {
            hint = "Ветка (main)"
            setText("main")
            setSingleLine(true)
        }
        val tokenInput = EditText(this).apply {
            hint = "GitHub token (Actions: write)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(repoInput)
            addView(refInput)
            addView(tokenInput)
            addView(text("Токен используется только для запуска сборки и не сохраняется приложением. Нужен доступ Actions: write к репозиторию JarBuilder.", 12f, muted))
        }
        AlertDialog.Builder(this)
            .setTitle("Облачная сборка")
            .setMessage("Укажи публичный GitHub-проект, который нужно собрать.")
            .setView(form)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Запустить", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val repository = repoInput.text.toString().trim()
                        val ref = refInput.text.toString().trim().ifBlank { "main" }
                        val token = tokenInput.text.toString().trim()
                        if (!repository.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) ||
                            !ref.matches(Regex("[A-Za-z0-9_./-]+")) || token.isBlank()) {
                            Toast.makeText(this, "Проверь репозиторий, ветку и токен", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        dialog.dismiss()
                        launchCloudBuild(repository, ref, token)
                    }
                }
                dialog.show()
            }
    }

    private fun launchCloudBuild(repository: String, ref: String, token: String) {
        log("Отправка задачи в GitHub Actions…")
        Thread {
            var connection: HttpURLConnection? = null
            try {
                val url = URL("https://api.github.com/repos/chikengangavno/JarBuilder/actions/workflows/build-java-project.yml/dispatches")
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 15000
                    doOutput = true
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    setRequestProperty("Content-Type", "application/json")
                }
                val body = JSONObject().put("ref", "main").put("inputs",
                    JSONObject().put("repository", repository).put("ref", ref).put("task", "build")).toString()
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val response = if (code in 200..299) "Задача принята GitHub Actions.\nПроект: $repository\nВетка: $ref\n\nОткрой Actions в репозитории JarBuilder, чтобы следить за сборкой." else {
                    val stream = connection.errorStream
                    val detail = stream?.bufferedReader()?.use { it.readText() } ?: "HTTP $code"
                    "GitHub отклонил запуск (HTTP $code):\n$detail"
                }
                runOnUiThread { log(response) }
            } catch (e: Exception) {
                runOnUiThread { log("Не удалось запустить облачную сборку: ${e.message}") }
            } finally {
                connection?.disconnect()
            }
        }.start()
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
        when (requestCode) {
            1 -> inspectArchive(uri)
            2 -> {
                selectedProject = queryName(uri)
                render()
                inspectProjectZip(uri)
            }
            5 -> securityCheck(uri)
            3, 4 -> {
                val target = File(cacheDir, if (requestCode == 3) "compare-first.jar" else "compare-second.jar")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
                if (requestCode == 3) compareA = target else compareB = target
                log("Выбран ${if (requestCode == 3) "первый" else "второй"} JAR: ${queryName(uri)}")
                if (compareA != null && compareB != null) compareArchives()
            }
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


    private fun inspectProjectZip(uri: Uri) {
        val temp = File(cacheDir, "project-${System.currentTimeMillis()}.zip")
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temp).use { output -> input.copyTo(output) }
            } ?: error("Не удалось открыть ZIP")
            val names = ZipFile(temp).use { zip ->
                val e = zip.entries()
                val list = mutableListOf<String>()
                while (e.hasMoreElements() && list.size < 5000) list.add(e.nextElement().name)
                list
            }
            val gradle = names.any { it.endsWith("build.gradle") || it.endsWith("build.gradle.kts") }
            val settings = names.any { it.endsWith("settings.gradle") || it.endsWith("settings.gradle.kts") }
            val maven = names.any { it.endsWith("pom.xml") }
            val wrapper = names.any { it.endsWith("gradlew") || it.endsWith("gradlew.bat") }
            val fabric = names.any { it.endsWith("fabric.mod.json") }
            val kind = when {
                gradle && fabric -> "Fabric / Gradle"
                gradle -> "Gradle"
                maven -> "Maven"
                else -> "Тип проекта не распознан"
            }
            log("ПРОВЕРКА ПРОЕКТА\n\nФайл: $selectedProject\nТип: $kind\n\n" +
                "build.gradle: ${if (gradle) "найден" else "нет"}\n" +
                "settings.gradle: ${if (settings) "найден" else "нет"}\n" +
                "Gradle Wrapper: ${if (wrapper) "найден" else "нет"}\n" +
                "Fabric mod: ${if (fabric) "найден" else "нет"}\n" +
                "pom.xml: ${if (maven) "найден" else "нет"}\n\n" +
                "Файлов в архиве: ${names.size}\n\nСборка ещё не запускается: Gradle runtime для Android находится в разработке.")
        } catch (e: Exception) {
            log("Ошибка анализа ZIP: ${e.message}")
        } finally { temp.delete() }
    }


    private fun securityCheck(uri: Uri) {
        val temp = File(cacheDir, "security-${System.currentTimeMillis()}.jar")
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temp).use { output -> input.copyTo(output) }
            } ?: error("Не удалось открыть файл")
            var totalBytes = 0L
            var count = 0
            val issues = mutableListOf<String>()
            val nativeFiles = mutableListOf<String>()
            val scripts = mutableListOf<String>()
            val seen = mutableSetOf<String>()
            ZipFile(temp).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    count++
                    if (!seen.add(entry.name)) issues.add("Повторяющаяся запись: ${entry.name}")
                    val normalized = entry.name.replace('\\', '/')
                    if (normalized.startsWith("/") || normalized.split("/").any { it == ".." }) {
                        issues.add("Небезопасный путь: ${entry.name}")
                    }
                    if (entry.size > 100L * 1024L * 1024L) issues.add("Очень большой файл: ${entry.name} (${entry.size} байт)")
                    if (entry.size > 0) totalBytes += entry.size
                    val lower = normalized.lowercase()
                    if (lower.endsWith(".so") || lower.endsWith(".dll") || lower.endsWith(".dylib")) nativeFiles.add(entry.name)
                    if (lower.endsWith(".sh") || lower.endsWith(".bat") || lower.endsWith(".ps1") || lower.endsWith(".exe")) scripts.add(entry.name)
                }
            }
            val report = buildString {
                append("ПРОВЕРКА БЕЗОПАСНОСТИ JAR\n\nФайл: ${queryName(uri)}\nЗаписей: $count\nСуммарный заявленный размер: ${totalBytes / 1024} КБ\n\n")
                append("Замечаний: ${issues.size}\n")
                append(issues.take(40).joinToString("\n"))
                append("\n\nНативные библиотеки: ${nativeFiles.size}\n")
                append(nativeFiles.take(20).joinToString("\n"))
                append("\n\nИсполняемые/скриптовые файлы: ${scripts.size}\n")
                append(scripts.take(20).joinToString("\n"))
                append("\n\nЭто структурная проверка архива, не антивирус и не гарантия безопасности.")
            }
            log(report)
        } catch (e: Exception) {
            log("Ошибка проверки безопасности: ${e.message}")
        } finally { temp.delete() }
    }

    private fun compareArchives() {
        val a = compareA ?: return
        val b = compareB ?: return
        try {
            val left = archiveHashes(a)
            val right = archiveHashes(b)
            val added = right.keys - left.keys
            val removed = left.keys - right.keys
            val changed = left.keys.intersect(right.keys).filter { left[it] != right[it] }
            val same = left.keys.intersect(right.keys).size - changed.size
            log("СРАВНЕНИЕ JAR\n\nПервый: ${left.size} файлов\nВторой: ${right.size} файлов\n\n" +
                "Добавлено: ${added.size}\nУдалено: ${removed.size}\nИзменено: ${changed.size}\nБез изменений: $same\n\n" +
                (if (added.isNotEmpty()) "ДОБАВЛЕНО\n" + added.take(80).joinToString("\n") + "\n\n" else "") +
                (if (removed.isNotEmpty()) "УДАЛЕНО\n" + removed.take(80).joinToString("\n") + "\n\n" else "") +
                (if (changed.isNotEmpty()) "ИЗМЕНЕНО\n" + changed.take(80).joinToString("\n") else "Содержимое совпадающих файлов одинаково."))
        } catch (e: Exception) { log("Не удалось сравнить JAR: ${e.message}") }
    }

    private fun archiveHashes(file: File): Map<String, String> {
        val result = linkedMapOf<String, String>()
        ZipFile(file).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (!entry.isDirectory) {
                    val digest = MessageDigest.getInstance("SHA-256")
                    zip.getInputStream(entry).use { input ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            digest.update(buffer, 0, count)
                        }
                    }
                    result[entry.name] = digest.digest().joinToString("") { "%02x".format(it) }
                }
            }
        }
        return result
    }

    private fun log(message: String) {
        if (::logView.isInitialized) logView.text = message
    }
}
