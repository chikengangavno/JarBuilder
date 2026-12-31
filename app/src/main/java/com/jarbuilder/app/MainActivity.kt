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
import android.widget.ListView
import android.widget.ArrayAdapter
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
import java.util.zip.ZipInputStream
import java.util.jar.Attributes
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import java.util.jar.Manifest
import java.net.URLConnection
import java.time.Instant
import java.security.MessageDigest

class MainActivity : Activity() {
    private var dark = true
    private var selectedProject = "Проект не выбран"
    private lateinit var root: LinearLayout
    private lateinit var logView: TextView
    private var compareA: File? = null
    private var compareB: File? = null
    private var pendingJar: File? = null
    private var pendingBackup: File? = null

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
        // Automatic release check; Android still requires user confirmation to install an APK.
        checkForAppUpdate()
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
        status.addView(text("  GitHub Actions • публичные проекты и ZIP GitHub", 12f, if (dark) Color.rgb(177, 224, 197) else Color.rgb(43, 104, 72), true))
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
        tools.addView(toolRow("05", "Сборка Minecraft-мода", "Fabric Loom / Forge / NeoForge через Gradle") { cloudBuildDialog() })
        tools.addView(toolRow("06", "История сборок", "Последние успешные и неудачные сборки") { showBuildHistory() })
        tools.addView(toolRow("07", "Офлайн-сборка мода из ZIP", "Использовать готовый production JAR или собрать его из build/classes и ресурсов") { pick(7) })
        tools.addView(toolRow("08", "Резервные копии проектов", "Сохранить ZIP проекта и восстановить его позже") { backupDialog() })
        tools.addView(toolRow("09", "Компиляция Java офлайн", "Скомпилировать .java из ZIP и собрать JAR") { pick(9) })
        tools.addView(toolRow("10", "Собрать мод из ZIP телефона", "Загрузить исходники и собрать Gradle-мод") { pick(11) })
        tools.addView(toolRow("11", "Встроенная Fabric-сборка", "ZIP → Java-компилятор → JAR без Termux") { pick(12) })
        tools.addView(toolRow("12", "Проверить обновления", "Скачать и установить новую версию JarBuilder") { checkForAppUpdate() })
        root.addView(tools)

        root.addView(text("Журнал", 18f, fg, true).apply { setPadding(0, dp(24), 0, dp(12)) })
        logView = text("Ожидание действий…", 12f, muted).apply {
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = shape(panel2, 14)
            setTextIsSelectable(true)
        }
        root.addView(logView)
        root.addView(text("JARBUILDER  •  VERSION 0.6.2  •  ANDROID 10+", 10f, muted, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(4))
        })
        setContentView(scroll)
    }


    private fun localModBuildDialog(uri: Uri) {
        val taskInput = EditText(this).apply { hint = "Gradle task"; setText("build"); setSingleLine(true) }
        val tokenInput = EditText(this).apply {
            hint = "GitHub token (classic: repo + workflow)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(taskInput); addView(tokenInput)
            addView(text("ZIP загрузится в новый приватный репозиторий GitHub. Поддерживаются Gradle и Maven; Java выбирается по настройкам проекта и версии Minecraft. Перед сборкой выполняются только безопасные исправления: например, выдача права запуска gradlew. Это меняет только атрибут файла, не исходный код и не зависимости; приложение покажет, что именно изменено. Нужен classic token со scopes repo и workflow. Архив до 20 МБ. Токен не сохраняется приложением.", 12f, muted))
        }
        val dialog = AlertDialog.Builder(this).setTitle("Сборка ZIP с телефона").setView(form)
            .setNegativeButton("Отмена", null).setPositiveButton("Загрузить и собрать", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val task = taskInput.text.toString().trim().ifBlank { "build" }
                val token = tokenInput.text.toString().trim()
                if (!task.matches(Regex("[A-Za-z0-9:_-]+")) || token.isBlank()) {
                    Toast.makeText(this, "Проверь Gradle task и GitHub token", Toast.LENGTH_LONG).show(); return@setOnClickListener
                }
                dialog.dismiss(); startPhoneZipBuild(uri, token, task)
            }
        }
        dialog.show()
    }

    private fun startPhoneZipBuild(uri: Uri, token: String, task: String) {
        Thread {
            try {
                val zip = File(cacheDir, "phone-mod-source.zip")
                contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(zip).use { out ->
                    val buffer = ByteArray(8192); var total = 0L
                    while (true) { val n = input.read(buffer); if (n < 0) break; total += n
                        if (total > 20L * 1024L * 1024L) error("ZIP превышает лимит 20 МБ")
                        out.write(buffer, 0, n)
                    }
                } } ?: error("Не удалось прочитать ZIP")
                ZipFile(zip).use { z -> if (z.entries().asSequence().none { !it.isDirectory }) error("ZIP пустой") }
                runOnUiThread { log("Создаю приватный репозиторий и загружаю исходники…") }
                val repoName = "jarbuilder-mod-" + System.currentTimeMillis().toString()
                val created = githubRequestJson("https://api.github.com/user/repos", token, "POST",
                    JSONObject().put("name", repoName).put("private", true).put("auto_init", true))
                val fullName = created.optString("full_name").ifBlank { error("GitHub не вернул имя репозитория") }
                val defaultBranch = created.optString("default_branch").ifBlank { "main" }
                val archive64 = android.util.Base64.encodeToString(zip.readBytes(), android.util.Base64.NO_WRAP)
                putGitHubContent(fullName, "mod-source.zip", archive64, token, "Upload private mod ZIP", defaultBranch)
                val workflow64 = android.util.Base64.encodeToString(privateModWorkflow.replace("__GRADLE_TASK__", task).toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP)
                putGitHubContent(fullName, ".github/workflows/build-mod.yml", workflow64, token, "Add mod build workflow", defaultBranch)
                runOnUiThread { log("Исходники загружены в приватный репозиторий $fullName. Проверяю регистрацию workflow…") }
                var workflow: JSONObject? = null
                var workflowError = ""
                for (attempt in 0 until 12) {
                    try {
                        workflow = githubGetJson("https://api.github.com/repos/$fullName/actions/workflows/build-mod.yml", token)
                        if (workflow.optLong("id") > 0L && workflow.optString("state") == "active") break
                        workflow = null
                        workflowError = "GitHub пока не активировал workflow"
                    } catch (e: Exception) {
                        workflowError = e.message.orEmpty()
                    }
                    Thread.sleep(2500)
                }
                val workflowId = workflow?.optLong("id") ?: 0L
                if (workflowId <= 0L) error("GitHub не зарегистрировал .github/workflows/build-mod.yml после загрузки. Причина: $workflowError. Проверь, что Actions разрешены в настройках репозитория и токен имеет права repo + workflow. Исходники сохранены в $fullName.")
                runOnUiThread { log("Workflow найден (ID $workflowId). Запускаю сборку…") }
                try {
                    githubRequestJson("https://api.github.com/repos/$fullName/actions/workflows/$workflowId/dispatches", token, "POST", JSONObject().put("ref", defaultBranch), true)
                } catch (e: Exception) {
                    error("Workflow найден, но GitHub отклонил запуск: ${e.message}. Проверь Actions permissions и scopes repo + workflow. Репозиторий: $fullName")
                }
                var runId = 0L
                for (i in 0 until 40) {
                    Thread.sleep(3000)
                    val runs = githubGetJson("https://api.github.com/repos/$fullName/actions/workflows/$workflowId/runs?event=workflow_dispatch&per_page=5", token).optJSONArray("workflow_runs") ?: continue
                    if (runs.length() > 0) { runId = runs.optJSONObject(0).optLong("id"); if (runId > 0L) break }
                }
                if (runId == 0L) error("Не удалось получить ID запуска сборки. Репозиторий: $fullName")
                var completed: JSONObject? = null
                for (i in 0 until 240) {
                    val state = githubGetJson("https://api.github.com/repos/$fullName/actions/runs/$runId", token)
                    if (state.optString("status") == "completed") { completed = state; break }
                    if (i % 5 == 0) { val status = state.optString("status"); runOnUiThread { log("Gradle: $status…") } }
                    Thread.sleep(3000)
                }
                val finalRun = completed ?: error("Сборка ещё выполняется. Репозиторий: $fullName")
                if (finalRun.optString("conclusion") != "success") {
                    val details = runCatching { fetchBuildLog(fullName, runId, token) }.getOrDefault("")
                    error("Сборка завершилась со статусом: ${finalRun.optString("conclusion")}." +
                        if (details.isNotBlank()) "\n\nЛОГ СБОРКИ:\n$details" else
                            "\nПодробный лог не прикреплён. Открой GitHub Actions, запуск #$runId.")
                }

                val artifacts = githubGetJson("https://api.github.com/repos/$fullName/actions/runs/$runId/artifacts", token)
                    .optJSONArray("artifacts") ?: error("GitHub не вернул список артефактов.")
                var artifactUrl: String? = null
                for (i in 0 until artifacts.length()) {
                    val item = artifacts.optJSONObject(i) ?: continue
                    if (item.optString("name") == "JarBuilder-project-JAR" && !item.optBoolean("expired")) {
                        artifactUrl = item.optString("archive_download_url")
                        break
                    }
                }
                val downloadUrl = artifactUrl ?: error("Сборка успешна, но JAR-артефакт не найден. Проверь, что проект создаёт JAR.")
                val artifactZip = downloadArtifactZip(downloadUrl, token)
                val jarFile = extractFirstJar(artifactZip)
                pendingJar = jarFile
                saveBuildHistory("Успешно", fullName, jarFile.name)
                runOnUiThread {
                    log("ГОТОВО! Сборка успешна. Получен файл ${jarFile.name}. Выбери место сохранения.")
                    val save = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/java-archive"
                        putExtra(Intent.EXTRA_TITLE, jarFile.name)
                    }
                    startActivityForResult(save, 6)
                }
            } catch (e: Exception) {
                val failure = e.message?.take(500) ?: e.javaClass.simpleName
                saveBuildHistory("Ошибка", queryName(uri), failure)
                runOnUiThread { log(buildErrorReport("ОБЛАЧНАЯ СБОРКА", failure)) }
            }
        }.start()
    }


    private fun saveBuildHistory(status: String, source: String, detail: String) {
        val prefs = getSharedPreferences("jarbuilder_history", MODE_PRIVATE)
        val old = runCatching { org.json.JSONArray(prefs.getString("items", "[]")) }.getOrDefault(org.json.JSONArray())
        val item = JSONObject().put("status", status).put("source", source).put("detail", detail)
            .put("time", java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date()))
        val updated = org.json.JSONArray().put(item)
        for (i in 0 until minOf(old.length(), 49)) updated.put(old.optJSONObject(i) ?: JSONObject())
        prefs.edit().putString("items", updated.toString()).apply()
    }

    private fun showBuildHistory() {
        val prefs = getSharedPreferences("jarbuilder_history", MODE_PRIVATE)
        val items = runCatching { org.json.JSONArray(prefs.getString("items", "[]")) }.getOrDefault(org.json.JSONArray())
        if (items.length() == 0) {
            AlertDialog.Builder(this).setTitle("История сборок").setMessage("Пока нет записей. Запусти облачную сборку — результат появится здесь.")
                .setPositiveButton("Закрыть", null).show()
            return
        }
        val lines = (0 until items.length()).mapNotNull { i ->
            val item = items.optJSONObject(i) ?: return@mapNotNull null
            val icon = if (item.optString("status") == "Успешно") "✓" else "!"
            icon + "  " + item.optString("time") + "\n" + item.optString("source") + "\n" + item.optString("detail")
        }
        val body = TextView(this).apply { text = lines.joinToString("\n\n────────────────\n\n"); textSize = 12f; setTextColor(fg); setPadding(dp(18), dp(12), dp(18), dp(12)); setTextIsSelectable(true) }
        AlertDialog.Builder(this).setTitle("История сборок · " + items.length())
            .setView(ScrollView(this).apply { addView(body) })
            .setNeutralButton("Очистить") { _, _ -> prefs.edit().remove("items").apply(); Toast.makeText(this, "История очищена", Toast.LENGTH_SHORT).show() }
            .setPositiveButton("Закрыть", null).show()
    }

    private fun fetchBuildLog(repository: String, runId: Long, token: String): String {
        val artifacts = githubGetJson("https://api.github.com/repos/$repository/actions/runs/$runId/artifacts", token)
            .optJSONArray("artifacts") ?: return ""
        var url = ""
        for (i in 0 until artifacts.length()) {
            val item = artifacts.optJSONObject(i) ?: continue
            if (item.optString("name") == "Minecraft-build-logs" && !item.optBoolean("expired")) {
                url = item.optString("archive_download_url")
                break
            }
        }
        if (url.isBlank()) return ""
        val archive = downloadArtifactZip(url, token)
        var result = ""
        ZipInputStream(archive.inputStream().buffered()).use { input ->
            while (true) {
                val entry = input.nextEntry ?: break
                if (!entry.isDirectory && entry.name.substringAfterLast('/') == "build.log") {
                    result = input.bufferedReader(Charsets.UTF_8).use { it.readText().takeLast(12000) }
                    break
                }
                input.closeEntry()
            }
        }
        return result
    }

    private fun githubGetJson(url: String, token: String): JSONObject {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20000
            readTimeout = 30000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        }
        try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val content = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) error("GitHub API HTTP $code: $content")
            return JSONObject(content)
        } finally { connection.disconnect() }
    }

    private fun downloadArtifactZip(url: String, token: String): File {
        val first = (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 20000
            readTimeout = 60000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        val location: String
        try {
            val code = first.responseCode
            if (code in 200..299) {
                val direct = File(cacheDir, "jarbuilder-artifact.zip")
                first.inputStream.use { input -> FileOutputStream(direct).use { input.copyTo(it) } }
                return direct
            }
            if (code !in 300..399) error("Не удалось скачать артефакт: HTTP $code")
            location = first.getHeaderField("Location") ?: error("GitHub не вернул ссылку загрузки.")
        } finally { first.disconnect() }
        val redirected = (URL(location).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20000
            readTimeout = 60000
        }
        val target = File(cacheDir, "jarbuilder-artifact.zip")
        try {
            if (redirected.responseCode !in 200..299) error("Ошибка скачивания ZIP артефакта.")
            redirected.inputStream.use { input -> FileOutputStream(target).use { input.copyTo(it) } }
        } finally { redirected.disconnect() }
        return target
    }

    private fun validateJarFile(file: File): Int {
        if (!file.isFile || file.length() <= 22L) error("JAR пустой или слишком маленький.")
        var fileCount = 0
        var classCount = 0
        ZipFile(file).use { jar ->
            val entries = jar.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                fileCount++
                if (entry.name.endsWith(".class", ignoreCase = false) && entry.size > 0L) classCount++
                // Read every entry fully so CRC/truncation errors are detected before saving.
                jar.getInputStream(entry).use { input ->
                    val buffer = ByteArray(8192)
                    while (input.read(buffer) != -1) { }
                }
            }
        }
        if (fileCount == 0) error("JAR не содержит файлов.")
        if (classCount == 0) error("JAR не содержит скомпилированных .class-файлов.")
        return classCount
    }

    private fun extractFirstJar(archive: File): File {
        if (!archive.isFile || archive.length() <= 22L) error("ZIP-артефакт пустой или повреждён.")
        val candidates = mutableListOf<File>()
        var index = 0
        var rejectedReason = "В артефакте нет файла JAR."
        ZipFile(archive).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory || !entry.name.endsWith(".jar", ignoreCase = true)) continue
                val candidate = File(cacheDir, "jarbuilder-candidate-${index++}.jar")
                try {
                    zip.getInputStream(entry).use { input ->
                        FileOutputStream(candidate).use { output -> input.copyTo(output) }
                    }
                    validateJarFile(candidate)
                    candidates.add(candidate)
                } catch (e: Exception) {
                    rejectedReason = "${entry.name}: ${e.message ?: "неверная структура JAR"}"
                    candidate.delete()
                }
            }
        }
        if (candidates.isEmpty()) error("Не найден ни один полноценный JAR с .class-файлами. Последняя ошибка: $rejectedReason")
        // Prefer the largest validated production archive; the workflow already excludes sources/dev JARs.
        val best = candidates.maxByOrNull { it.length() } ?: error("Не удалось выбрать JAR.")
        val output = File(cacheDir, "JarBuilder-result.jar")
        if (output.exists() && !output.delete()) error("Не удалось заменить предыдущий результат сборки.")
        if (!best.renameTo(output)) {
            best.copyTo(output, overwrite = true)
            best.delete()
        }
        candidates.filter { it != best }.forEach { it.delete() }
        validateJarFile(output)
        return output
    }


    private fun checkForAppUpdate() {
        log("ПРОВЕРКА ОБНОВЛЕНИЙ\\n\\nПодключаюсь к GitHub…")
        Thread {
            try {
                val connection = (URL("https://api.github.com/repos/chikengangavno/JarBuilder/releases/latest").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000; readTimeout = 20000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "JarBuilder-Android")
                }
                val release = try {
                    if (connection.responseCode !in 200..299) error("GitHub вернул HTTP ${connection.responseCode}")
                    JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                } finally { connection.disconnect() }
                val tag = release.optString("tag_name")
                val assets = release.optJSONArray("assets") ?: error("В релизе нет APK")
                var apkUrl = ""
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    if (asset.optString("name").endsWith(".apk", true)) { apkUrl = asset.optString("browser_download_url"); break }
                }
                if (apkUrl.isBlank()) error("В последнем релизе не найден APK")
                val current = packageManager.getPackageInfo(packageName, 0).versionName ?: "0"
                if (tag.removePrefix("v") == current) {
                    runOnUiThread { log("ОБНОВЛЕНИЕ НЕ ТРЕБУЕТСЯ\\n\\nУстановлена последняя версия: $current") }
                    return@Thread
                }
                runOnUiThread { log("НАЙДЕНО ОБНОВЛЕНИЕ\\n\\nУстановлена: $current\\nДоступна: $tag\\n\\nСкачиваю APK…") }
                val updateDir = File(cacheDir, "updates").apply { mkdirs() }
                val apk = File(updateDir, "JarBuilder-update.apk")
                val download = (URL(apkUrl).openConnection() as HttpURLConnection).apply { connectTimeout = 20000; readTimeout = 60000; instanceFollowRedirects = true }
                try {
                    if (download.responseCode !in 200..299) error("Не удалось скачать APK: HTTP ${download.responseCode}")
                    if (download.contentLengthLong > 150L * 1024L * 1024L) error("APK превышает лимит 150 МБ")
                    download.inputStream.use { input -> FileOutputStream(apk).use { output ->
                        val buffer = ByteArray(16384); var total = 0L
                        while (true) { val n = input.read(buffer); if (n < 0) break; total += n
                            if (total > 150L * 1024L * 1024L) error("APK превышает лимит 150 МБ")
                            output.write(buffer, 0, n)
                        }
                    } }
                } finally { download.disconnect() }
                if (apk.length() < 100_000L) error("Скачанный APK слишком маленький или повреждён")
                runOnUiThread {
                    try {
                        val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.fileprovider", apk)
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        if (android.os.Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
                            log("APK скачан. Разреши установку обновлений для JarBuilder в настройках Android, затем снова нажми «Проверить обновления».")
                            val settings = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
                            startActivity(settings)
                        } else {
                            log("APK скачан. Открываю системную установку…")
                            startActivity(intent)
                        }
                    } catch (e: Exception) { log("Не удалось запустить установщик: ${e.message}") }
                }
            } catch (e: Exception) {
                runOnUiThread { log("ОШИБКА ОБНОВЛЕНИЯ\\n\\n${e.message ?: e.javaClass.simpleName}") }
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
            7 -> buildLocalJar(uri)
            8 -> createProjectBackup(uri)
            9 -> compileJavaProject(uri)
            11 -> localModBuildDialog(uri)
            12 -> embeddedFabricBuildDialog(uri)
            10 -> {
                val source = pendingBackup ?: return
                try {
                    contentResolver.openOutputStream(uri)?.use { output -> source.inputStream().use { it.copyTo(output) } }
                        ?: error("Не удалось открыть место сохранения.")
                    log("Резервная копия восстановлена: ${queryName(uri)}")
                } catch (e: Exception) { log("Ошибка восстановления: ${e.message}") }
            }
            6 -> {
                val source = pendingJar ?: return
                try {
                    contentResolver.openOutputStream(uri)?.use { output -> source.inputStream().use { it.copyTo(output) } }
                        ?: error("Не удалось открыть место сохранения.")
                    log("JAR сохранён: ${queryName(uri)}")
                } catch (e: Exception) {
                    log("Ошибка сохранения JAR: ${e.message}")
                }
            }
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
        val temp = File(cacheDir, "viewer-${System.currentTimeMillis()}.jar")
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temp).use { output -> input.copyTo(output) }
            } ?: error("Не удалось открыть файл")
            val entries = ZipFile(temp).use { zip ->
                val e = zip.entries()
                val list = mutableListOf<String>()
                while (e.hasMoreElements() && list.size < 2000) {
                    val item = e.nextElement()
                    if (!item.isDirectory) list.add(item.name)
                }
                list
            }
            if (entries.isEmpty()) error("В архиве нет файлов")
            log("JAR открыт: ${queryName(uri)}\nФайлов: ${entries.size}\nНажми на элемент в списке, чтобы посмотреть содержимое.")
            showJarBrowser(temp, entries)
        } catch (e: Exception) {
            temp.delete()
            log("Ошибка чтения архива: ${e.message}")
        }
    }

    private fun readableSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes Б"
        bytes < 1024 * 1024 -> "${bytes / 1024} КБ"
        else -> String.format(java.util.Locale.US, "%.2f МБ", bytes / (1024.0 * 1024.0))
    }

    private fun showJarBrowser(archive: File, entries: List<String>) {
        val filtered = entries.toMutableList()
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, filtered)
        val search = EditText(this).apply {
            hint = "Поиск: .class, fabric.mod.json…"
            setSingleLine(true)
            textSize = 14f
            setTextColor(fg)
            setHintTextColor(muted)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setBackgroundColor(panel2)
        }
        val list = ListView(this).apply {
            this.adapter = adapter
            dividerHeight = dp(1)
            setOnItemClickListener { _, _, position, _ ->
                showJarEntry(archive, adapter.getItem(position) ?: return@setOnItemClickListener)
            }
        }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val q = s?.toString()?.trim().orEmpty()
                adapter.clear()
                adapter.addAll(entries.filter { it.contains(q, ignoreCase = true) })
                adapter.notifyDataSetChanged()
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(4))
            addView(search, LinearLayout.LayoutParams(-1, dp(48)))
            addView(list, LinearLayout.LayoutParams(-1, dp(420)))
        }
        AlertDialog.Builder(this)
            .setTitle("Содержимое JAR · ${entries.size}")
            .setView(container)
            .setPositiveButton("Закрыть", null)
            .show()
    }

    private fun showJarEntry(archive: File, name: String) {
        try {
            val details = ZipFile(archive).use { zip ->
                val entry = zip.getEntry(name) ?: error("Файл не найден")
                val bytes = zip.getInputStream(entry).use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var remaining = 100 * 1024 + 1
                    while (remaining > 0) {
                        val count = input.read(buffer, 0, minOf(buffer.size, remaining))
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        remaining -= count
                    }
                    output.toByteArray()
                }
                val truncated = bytes.size > 100 * 1024
                val data = if (truncated) bytes.copyOf(100 * 1024) else bytes
                val isClass = name.endsWith(".class", true)
                val isText = !isClass && (name.endsWith(".json", true) || name.endsWith(".mf", true) ||
                    name.endsWith(".toml", true) || name.endsWith(".properties", true) ||
                    name.endsWith(".xml", true) || name.endsWith(".txt", true) ||
                    name.endsWith(".cfg", true) || name.endsWith(".yml", true) ||
                    name.endsWith(".yaml", true) || name.endsWith(".accesswidener", true))
                when {
                    isClass -> {
                        val major = if (data.size >= 8) (((data[6].toInt() and 255) shl 8) or (data[7].toInt() and 255)) else -1
                        val javaVersion = if (major >= 45) major - 44 else -1
                        "Java class\n\nРазмер: ${readableSize(entry.size)}\nВерсия class-файла: $major${if (javaVersion > 0) " (примерно Java $javaVersion)" else ""}\n\nПервые байты:\n" +
                            data.take(64).joinToString(" ") { "%02X".format(it) } +
                            "\n\nБайт-код не декомпилируется в этой версии просмотрщика."
                    }
                    isText -> data.toString(Charsets.UTF_8) + if (truncated) "\n\n…файл обрезан на 100 КБ" else ""
                    else -> "Бинарный ресурс\n\nИмя: $name\nРазмер: ${readableSize(entry.size)}\nТип: содержимое не отображается как текст.\nПервые байты:\n" +
                        data.take(64).joinToString(" ") { "%02X".format(it) }
                }
            }
            val body = TextView(this).apply {
                text = details
                textSize = 12f
                setTextColor(fg)
                setPadding(dp(18), dp(12), dp(18), dp(12))
                setTextIsSelectable(true)
            }
            val scroll = ScrollView(this).apply { addView(body) }
            AlertDialog.Builder(this)
                .setTitle(name.substringAfterLast('/'))
                .setView(scroll)
                .setPositiveButton("Назад") { _, _ -> inspectArchiveFromCache(archive) }
                .show()
        } catch (e: Exception) { log("Ошибка просмотра элемента: ${e.message}") }
    }

    private fun inspectArchiveFromCache(archive: File) {
        try {
            val entries = ZipFile(archive).use { zip ->
                val e = zip.entries()
                val list = mutableListOf<String>()
                while (e.hasMoreElements() && list.size < 2000) {
                    val item = e.nextElement()
                    if (!item.isDirectory) list.add(item.name)
                }
                list
            }
            showJarBrowser(archive, entries)
        } catch (e: Exception) { log("Ошибка списка JAR: ${e.message}") }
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



    private fun backupDirectory(): File = File(filesDir, "project_backups").apply { mkdirs() }
    private fun backupDialog() {
        val backups = backupDirectory().listFiles()?.filter { it.isFile && it.extension.equals("zip", true) }?.sortedByDescending { it.lastModified() }.orEmpty()
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(4))
            addView(text("Копии хранятся внутри приложения. Последние 10 архивов сохраняются автоматически.", 12f, muted))
            addView(primaryButton("Создать копию ZIP-проекта") { pick(8) }.apply { setPadding(0, dp(12), 0, dp(12)) })
            addView(primaryButton("Открыть список копий (${backups.size})") { showProjectBackups() }.apply { setPadding(0, dp(4), 0, dp(4)) })
        }
        AlertDialog.Builder(this).setTitle("Резервные копии").setView(body).setNegativeButton("Закрыть", null).show()
    }
    private fun createProjectBackup(uri: Uri) {
        Thread { createProjectBackupWorker(uri) }.start()
    }

    private fun createProjectBackupWorker(uri: Uri) {
        val sourceName = queryName(uri)
        val safeName = sourceName.substringBeforeLast('.', sourceName).replace(Regex("[^A-Za-z0-9А-Яа-я_-]"), "_").take(40).ifBlank { "project" }
        val target = File(backupDirectory(), "${safeName}-${System.currentTimeMillis()}.zip")
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > 250L * 1024L * 1024L) error("Архив больше лимита резервной копии 250 МБ.")
                        output.write(buffer, 0, count)
                    }
                }
            } ?: error("Не удалось прочитать выбранный ZIP.")
            val verifiedEntries = verifyBackupArchive(target)
            val backups = backupDirectory().listFiles()?.filter { it.isFile && it.extension.equals("zip", true) }?.sortedByDescending { it.lastModified() }.orEmpty()
            backups.drop(10).forEach { it.delete() }
            saveBuildHistory("Резервная копия", sourceName, target.name)
            log("РЕЗЕРВНАЯ КОПИЯ СОЗДАНА\n\nИсточник: $sourceName\nРазмер: ${readableSize(target.length())}\nХранение: внутренняя папка приложения\n\nПроверено файлов в архиве: ${verifiedEntries}\nСохранено копий: ${minOf(10, backups.size + 1)}")
            runOnUiThread { Toast.makeText(this, "Резервная копия сохранена", Toast.LENGTH_SHORT).show() }
        } catch (e: Exception) {
            target.delete()
            log("ОШИБКА РЕЗЕРВНОГО КОПИРОВАНИЯ\n\n${e.message}")
        }
    }
    private fun verifyBackupArchive(file: File): Int {
        var entriesChecked = 0
        var expandedBytes = 0L
        ZipFile(file).use { zip ->
            val entries = zip.entries()
            val buffer = ByteArray(8192)
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                zip.getInputStream(entry).use { input ->
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        expandedBytes += count
                        if (expandedBytes > 1024L * 1024L * 1024L) error("Распакованный размер архива превышает лимит проверки 1 ГБ.")
                    }
                }
                entriesChecked++
            }
        }
        if (entriesChecked == 0) error("В ZIP нет файлов.")
        return entriesChecked
    }

    private fun showProjectBackups() {
        val backups = backupDirectory().listFiles()?.filter { it.isFile && it.extension.equals("zip", true) }?.sortedByDescending { it.lastModified() }.orEmpty()
        if (backups.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Резервные копии").setMessage("Пока нет сохранённых копий. Нажми «Создать копию ZIP-проекта».").setPositiveButton("Закрыть", null).show()
            return
        }
        val labels = backups.map { file ->
            val date = java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date(file.lastModified()))
            "${file.name}\n$date · ${readableSize(file.length())}"
        }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Резервные копии · ${backups.size}").setItems(labels) { _, index ->
            val selected = backups[index]
            AlertDialog.Builder(this).setTitle(selected.name).setItems(arrayOf("Восстановить в выбранную папку", "Удалить копию")) { _, action ->
                if (action == 0) {
                    pendingBackup = selected
                    val save = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/zip"
                        putExtra(Intent.EXTRA_TITLE, selected.name)
                    }
                    startActivityForResult(save, 10)
                } else {
                    if (selected.delete()) log("Резервная копия удалена: ${selected.name}") else log("Не удалось удалить резервную копию.")
                }
            }.setNegativeButton("Отмена", null).show()
        }.setPositiveButton("Закрыть", null).show()
    }

    private fun embeddedFabricBuildDialog(uri: Uri) {
        val versionInput = EditText(this).apply {
            hint = "Minecraft version (например 26.1.2)"
            setText("26.1.2")
            setSingleLine(true)
        }
        val idInput = EditText(this).apply {
            hint = "Mod ID (a-z, 0-9, _)"
            setText("my_fabric_mod")
            setSingleLine(true)
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(versionInput)
            addView(idInput)
            addView(text("Сборка выполняется встроенным ECJ-компилятором Android. ZIP должен содержать src/main/java, src/main/resources и JAR-зависимости в libs/. Если код импортирует net.minecraft.*, соответствующие совместимые API/JAR должны уже находиться в ZIP: встроенный компилятор пока не выполняет remap Minecraft как Fabric Loom.", 12f, muted))
        }
        AlertDialog.Builder(this).setTitle("Встроенная Fabric-сборка").setView(form)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Собрать JAR", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val version = versionInput.text.toString().trim()
                        val modId = idInput.text.toString().trim()
                        if (!version.matches(Regex("[0-9]+\\.[0-9]+(?:\\.[0-9]+)?(?:[-+A-Za-z0-9.]*)?")) ||
                            !modId.matches(Regex("[a-z][a-z0-9_]{1,63}"))) {
                            Toast.makeText(this, "Проверь версию Minecraft и Mod ID", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        dialog.dismiss()
                        compileJavaProject(uri, version, modId)
                    }
                }
                dialog.show()
            }
    }

    private fun compileJavaProject(uri: Uri, fabricMinecraftVersion: String? = null, fabricModId: String? = null) {
        log("ФАЙЛ ВЫБРАН: ${queryName(uri)}\n\nПодготовка проекта…")
        Thread {
        val work = File(cacheDir, "java-compile-${System.currentTimeMillis()}")
        val archive = File(work, "source.zip")
        val sourcesDir = File(work, "sources")
        val classesDir = File(work, "classes")
        val resourcesDir = File(work, "resources")
        val librariesDir = File(work, "libs")
        val outputJar = File(cacheDir, "JarBuilder-compiled-${System.currentTimeMillis()}.jar")
        try {
            work.mkdirs()
            sourcesDir.mkdirs()
            classesDir.mkdirs()
            resourcesDir.mkdirs()
            librariesDir.mkdirs()

            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(archive).use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > 250L * 1024L * 1024L) error("ZIP проекта больше лимита 250 МБ.")
                        output.write(buffer, 0, count)
                    }
                }
            } ?: error("Не удалось открыть ZIP проекта.")

            var sourceCount = 0
            var testSourceCount = 0
            var resourceCount = 0
            var dependencyCount = 0
            var entryCount = 0
            var expandedBytes = 0L
            val sourceFiles = mutableListOf<File>()
            val dependencies = mutableListOf<File>()
            val resourceFiles = mutableListOf<Pair<File, String>>()

            ZipFile(archive).use { zip ->
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    entryCount++
                    if (entryCount > 30000) error("В ZIP слишком много файлов (лимит 30 000).")
                    val name = entry.name.replace('\\', '/')
                    if (name.startsWith("/") || name.split("/").any { it == ".." }) continue
                    val lower = name.lowercase()
                    if (entry.size > 100L * 1024L * 1024L) error("Файл внутри ZIP превышает лимит 100 МБ: $name")

                    val isTestJava = lower.endsWith(".java") && (
                        lower.startsWith("src/test/java/") ||
                        "/src/test/java/" in "/$lower" ||
                        lower.startsWith("test/") || lower.startsWith("tests/")
                    )
                    if (isTestJava) { testSourceCount++; continue }
                    val isJava = lower.endsWith(".java") &&
                        !lower.startsWith("build/") && !lower.startsWith("target/")
                    val libraryPath = lower.startsWith("libs/") || lower.startsWith("lib/") ||
                        lower.startsWith("dependencies/") || lower.startsWith("gradle/dependencies/") ||
                        lower.startsWith("build/dependencies/") || lower.startsWith("target/dependency/") ||
                        "/libs/" in "/$lower" || "/lib/" in "/$lower" ||
                        "/dependencies/" in "/$lower" || "/.m2/repository/" in "/$lower" ||
                        "/.gradle/caches/modules-2/files-2.1/" in "/$lower"
                    val targetRelativePath = lower.substringAfterLast("/target/", lower.removePrefix("target/"))
                    val isMavenOutputJar = (lower.startsWith("target/") || "/target/" in "/$lower") &&
                        targetRelativePath.count { it == '/' } == 0
                    val isBuildOutputJar = lower.startsWith("build/libs/") ||
                        "/build/libs/" in "/$lower" || isMavenOutputJar
                    val isLibrary = lower.endsWith(".jar") && libraryPath && !isBuildOutputJar ||
                        lower.endsWith(".jar") && !name.contains("/") && !isBuildOutputJar
                    val resourcePrefix = when {
                        "src/main/resources/" in name -> name.substringAfter("src/main/resources/")
                        "src/resources/" in name -> name.substringAfter("src/resources/")
                        name.startsWith("resources/") -> name.removePrefix("resources/")
                        "app/src/main/resources/" in name -> name.substringAfter("app/src/main/resources/")
                        else -> ""
                    }
                    if (!isJava && !isLibrary && resourcePrefix.isBlank()) continue

                    val destination = when {
                        isJava -> File(sourcesDir, "src$sourceCount/${name.substringAfterLast('/')}")
                        isLibrary -> File(librariesDir, "dep${dependencyCount}_${name.substringAfterLast('/')}")
                        else -> File(resourcesDir, resourcePrefix)
                    }
                    destination.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input ->
                        FileOutputStream(destination).use { output ->
                            val buffer = ByteArray(8192)
                            var localBytes = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                localBytes += count
                                expandedBytes += count
                                if (localBytes > 100L * 1024L * 1024L) error("Распакованный файл превышает лимит 100 МБ: $name")
                                if (expandedBytes > 1024L * 1024L * 1024L) error("Распакованный проект превышает лимит 1 ГБ.")
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                    when {
                        isJava -> { sourceFiles.add(destination); sourceCount++ }
                        isLibrary -> { dependencies.add(destination); dependencyCount++ }
                        else -> { resourceFiles.add(destination to resourcePrefix); resourceCount++ }
                    }
                }
            }

            if (fabricMinecraftVersion != null && fabricModId != null &&
                resourceFiles.none { it.second.equals("fabric.mod.json", ignoreCase = true) }) {
                val sourceText = sourceFiles.joinToString("\n") { runCatching { it.readText(Charsets.UTF_8) }.getOrDefault("") }
                val packageName = Regex("(?m)^\\s*package\\s+([A-Za-z0-9_.]+)\\s*;").find(sourceText)?.groupValues?.get(1).orEmpty()
                val initializerClass = Regex("class\\s+([A-Za-z_][A-Za-z0-9_]*)[^{]*implements\\s+(?:[A-Za-z0-9_.]+\\.)?ModInitializer", RegexOption.DOT_MATCHES_ALL)
                    .find(sourceText)?.groupValues?.get(1)
                val entrypoints = org.json.JSONArray()
                if (initializerClass != null) entrypoints.put(if (packageName.isBlank()) initializerClass else "$packageName.$initializerClass")
                val metadata = JSONObject()
                    .put("schemaVersion", 1)
                    .put("id", fabricModId)
                    .put("version", "1.0.0")
                    .put("name", fabricModId.replace('_', ' ').replaceFirstChar { it.uppercase() })
                    .put("description", "Built with JarBuilder on Android")
                    .put("environment", "*")
                    .put("depends", JSONObject()
                        .put("fabricloader", ">=0.16.0")
                        .put("minecraft", "~$fabricMinecraftVersion")
                        .put("java", ">=17"))
                if (initializerClass != null) metadata.put("entrypoints", JSONObject().put("main", entrypoints))
                val metadataFile = File(resourcesDir, "fabric.mod.json")
                metadataFile.parentFile?.mkdirs()
                metadataFile.writeText(metadata.toString(2), Charsets.UTF_8)
                resourceFiles.add(metadataFile to "fabric.mod.json")
                resourceCount++
            }
            if (sourceFiles.isEmpty()) error("В ZIP не найдены исходники .java. Выбери архив с Java-кодом.")
            // ART boot jars contain DEX bytecode, not JVM .class files. Use the
            // compile-time Java API stubs extracted from the Android SDK at APK build time.
            val javaCoreStubs = File(cacheDir, "java-core-stubs.jar")
            if (!javaCoreStubs.exists() || javaCoreStubs.length() == 0L) {
                assets.open("java-core-stubs.jar").use { input ->
                    FileOutputStream(javaCoreStubs).use { output -> input.copyTo(output) }
                }
            }
            if (!javaCoreStubs.exists() || javaCoreStubs.length() == 0L) {
                error("Не найдена встроенная библиотека Java-классов для компилятора.")
            }
            ZipFile(javaCoreStubs).use { stubs ->
                if (stubs.getEntry("java/lang/Object.class") == null ||
                    stubs.getEntry("java/lang/String.class") == null) {
                    error("Встроенная библиотека Java-классов повреждена или неполная.")
                }
            }
            val bootClasspath = javaCoreStubs.absolutePath
            val classpath = (listOf(bootClasspath) + dependencies.map { it.absolutePath })
                .distinct()
                .joinToString(File.pathSeparator)
            val args = mutableListOf(
                "-encoding", "UTF-8",
                "-source", "8",
                "-target", "8",
                "-proc:none",
                "-d", classesDir.absolutePath,
                "-bootclasspath", bootClasspath,
                "-classpath", classpath
            )
            args.addAll(sourceFiles.map { it.absolutePath })

            runOnUiThread {
                val dependencyNames = dependencies.take(12).joinToString("\n") { it.name }
                log("КОМПИЛЯЦИЯ JAVA\n\nИсходников: $sourceCount\nJAR-зависимостей: $dependencyCount" +
                    (if (dependencyNames.isNotBlank()) "\n$dependencyNames" else "") +
                    (if (dependencyCount > 12) "\n…и ещё ${dependencyCount - 12}" else "") +
                    "\n\nЗапускаю Eclipse Java Compiler…")
            }
            val diagnostics = java.io.StringWriter()
            val writer = java.io.PrintWriter(diagnostics)
            val compiler = Class.forName("org.eclipse.jdt.core.compiler.batch.BatchCompiler")
            val progressType = Class.forName("org.eclipse.jdt.core.compiler.CompilationProgress")
            val compileMethod = compiler.getMethod(
                "compile",
                Array<String>::class.java,
                java.io.PrintWriter::class.java,
                java.io.PrintWriter::class.java,
                progressType
            )
            val compiled = compileMethod.invoke(null, args.toTypedArray(), writer, writer, null) as? Boolean
                ?: error("Компилятор не вернул результат.")
            writer.flush()
            if (!compiled) error("Компиляция завершилась с ошибками:\n${diagnostics.toString().takeLast(9000)}")

            val manifest = Manifest().apply {
                mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
                mainAttributes[Attributes.Name("Created-By")] = "JarBuilder"
            }
            var classCount = 0
            var resourceAdded = 0
            JarOutputStream(FileOutputStream(outputJar), manifest).use { jar ->
                val buffer = ByteArray(8192)
                val addedEntries = mutableSetOf<String>()
                fun addFile(file: File, entryName: String): Boolean {
                    if (entryName.isBlank() || entryName.startsWith("/") ||
                        entryName.split("/").any { it == ".." } || !addedEntries.add(entryName)) return false
                    jar.putNextEntry(JarEntry(entryName))
                    file.inputStream().use { input ->
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            jar.write(buffer, 0, count)
                        }
                    }
                    jar.closeEntry()
                    return true
                }
                classesDir.walkTopDown().filter { it.isFile }.forEach { file ->
                    val name = file.relativeTo(classesDir).invariantSeparatorsPath
                    if (addFile(file, name)) classCount++
                }
                resourceFiles.forEach { (file, name) ->
                    if (addFile(file, name)) resourceAdded++
                }
            }
            if (classCount == 0) error("Компилятор не создал .class-файлы.")
            ZipFile(outputJar).use { jar ->
                if (jar.entries().asSequence().none { !it.isDirectory }) error("Получился пустой JAR.")
            }
            pendingJar = outputJar
            saveBuildHistory("Успешно", queryName(uri), "Встроенная ECJ-компиляция: $sourceCount исходников, $classCount классов")
            runOnUiThread {
                log("ЛОКАЛЬНАЯ КОМПИЛЯЦИЯ ГОТОВА\n\nИсходников: $sourceCount\nТестовых файлов пропущено: $testSourceCount\nСкомпилировано классов: $classCount\nЗависимостей JAR: $dependencyCount\nРесурсов добавлено: $resourceAdded\nРазмер JAR: ${readableSize(outputJar.length())}\n\nВыбери место сохранения.")
                val save = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/java-archive"
                    putExtra(Intent.EXTRA_TITLE, outputJar.name)
                }
                startActivityForResult(save, 6)
            }
        } catch (e: Exception) {
            val failure = e.cause?.message ?: e.message ?: e.javaClass.simpleName
            saveBuildHistory("Ошибка", queryName(uri), buildErrorReport("ЛОКАЛЬНАЯ КОМПИЛЯЦИЯ", failure).take(900))
            runOnUiThread { log(buildErrorReport("ЛОКАЛЬНАЯ КОМПИЛЯЦИЯ", failure)) }
        } finally {
            work.deleteRecursively()
        }
        }.start()
    }

    private fun buildLocalJar(uri: Uri) {
        Thread { buildLocalJarWorker(uri) }.start()
    }

    private fun buildLocalJarWorker(uri: Uri) {
        val sourceZip = File(cacheDir, "local-project-${System.currentTimeMillis()}.zip")
        val outputJar = File(cacheDir, "JarBuilder-local-${System.currentTimeMillis()}.jar")
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(sourceZip).use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > 250L * 1024L * 1024L) error("ZIP проекта больше лимита 250 МБ.")
                        output.write(buffer, 0, count)
                    }
                }
            } ?: error("Не удалось открыть ZIP проекта")

            var classCount = 0
            var resourceCount = 0
            var expandedBytes = 0L
            var modMetadataFound = false
            var entriesSeen = 0
            ZipFile(sourceZip).use { zip ->
                val readyJar = zip.entries().asSequence()
                    .filter { entry ->
                        if (entry.isDirectory) return@filter false
                        val path = entry.name.replace('\\', '/').lowercase()
                        val inOutputFolder = path.contains("/build/libs/") || path.startsWith("build/libs/") ||
                            path.contains("/target/") || path.startsWith("target/")
                        inOutputFolder && path.endsWith(".jar") &&
                            !path.endsWith("-dev.jar") && !path.endsWith("-sources.jar") &&
                            !path.endsWith("-javadoc.jar") && !path.substringAfterLast('/').startsWith("original-")
                    }
                    .sortedBy { entry ->
                        val name = entry.name.lowercase()
                        when {
                            "remapped" in name -> 0
                            "shadow" in name || "-all" in name -> 1
                            else -> 2
                        }
                    }
                    .firstOrNull()
                if (readyJar != null) {
                    if (readyJar.size > 150L * 1024L * 1024L) error("Готовый JAR превышает лимит 150 МБ.")
                    zip.getInputStream(readyJar).use { input ->
                        FileOutputStream(outputJar).use { output -> input.copyTo(output) }
                    }
                    var readyClassCount = 0
                    var readyResourceCount = 0
                    ZipFile(outputJar).use { builtJar ->
                        val builtEntries = builtJar.entries().asSequence().filter { !it.isDirectory }.toList()
                        readyClassCount = builtEntries.count { it.name.endsWith(".class", true) }
                        readyResourceCount = builtEntries.count { !it.name.endsWith(".class", true) }
                        modMetadataFound = builtEntries.any {
                            it.name.equals("fabric.mod.json", true) ||
                                it.name.equals("META-INF/mods.toml", true) ||
                                it.name.equals("META-INF/neoforge.mods.toml", true) ||
                                it.name.equals("mcmod.info", true)
                        }
                    }
                    if (readyClassCount > 0) {
                        pendingJar = outputJar
                        saveBuildHistory("Успешно", queryName(uri), "Использован готовый production JAR: " + readyJar.name)
                        log("ГОТОВЫЙ MOD JAR НАЙДЕН\n\nФайл: " + readyJar.name +
                            "\nКлассов: " + readyClassCount +
                            "\nРесурсов: " + readyResourceCount +
                            "\nМетаданные мода: " + if (modMetadataFound) "найдены" else "не найдены" +
                            "\n\nJAR уже собран проектом; Gradle/Loom повторно не запускались. Выбери место сохранения.")
                        val save = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "application/java-archive"
                            putExtra(Intent.EXTRA_TITLE, readyJar.name)
                        }
                        runOnUiThread { startActivityForResult(save, 6) }
                        return
                    }
                    outputJar.delete()
                }
                val selected = linkedMapOf<String, java.util.zip.ZipEntry>()
                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory) continue
                    entriesSeen++
                    if (entriesSeen > 30000) error("В ZIP слишком много файлов (лимит 30 000).")
                    val original = entry.name.replace('\\', '/')
                    if (original.startsWith("/") || original.split("/").any { it == ".." }) continue
                    val lower = original.lowercase()
                    if (lower.endsWith(".sf") || lower.endsWith(".rsa") || lower.endsWith(".dsa") ||
                        lower.endsWith(".ec") || lower == "meta-inf/manifest.mf") continue

                    val outputName = when {
                        "/build/classes/java/main/" in "/$original" ->
                            original.substringAfter("/build/classes/java/main/")
                        original.startsWith("build/classes/java/main/") ->
                            original.removePrefix("build/classes/java/main/")
                        "/build/classes/kotlin/main/" in "/$original" ->
                            original.substringAfter("/build/classes/kotlin/main/")
                        original.startsWith("build/classes/kotlin/main/") ->
                            original.removePrefix("build/classes/kotlin/main/")
                        "/build/classes/groovy/main/" in "/$original" ->
                            original.substringAfter("/build/classes/groovy/main/")
                        original.startsWith("build/classes/groovy/main/") ->
                            original.removePrefix("build/classes/groovy/main/")
                        "/build/resources/main/" in "/$original" ->
                            original.substringAfter("/build/resources/main/")
                        original.startsWith("build/resources/main/") ->
                            original.removePrefix("build/resources/main/")
                        "/target/classes/" in "/$original" ->
                            original.substringAfter("/target/classes/")
                        original.startsWith("target/classes/") ->
                            original.removePrefix("target/classes/")
                        "/src/main/resources/" in "/$original" ->
                            original.substringAfter("/src/main/resources/")
                        original.startsWith("src/main/resources/") ->
                            original.removePrefix("src/main/resources/")
                        "/out/production/" in "/$original" ->
                            original.substringAfter("/out/production/").substringAfter("/")
                        original.startsWith("out/production/") ->
                            original.removePrefix("out/production/").substringAfter("/")
                        original.startsWith("bin/") -> original.removePrefix("bin/")
                        original.startsWith("classes/") -> original.removePrefix("classes/")
                        original.startsWith("META-INF/") || original.startsWith("assets/") ||
                            original.startsWith("data/") || lower == "fabric.mod.json" ||
                            lower == "pack.mcmeta" || lower == "mcmod.info" -> original
                        lower.endsWith(".class") -> original
                        else -> ""
                    }
                    if (outputName.isBlank() || outputName.startsWith("/") ||
                        outputName.split("/").any { it == ".." }) continue

                    val isClass = outputName.endsWith(".class", true)
                    val isResource = !isClass && (
                        "/build/classes/java/main/" in "/$original" ||
                        "/build/classes/kotlin/main/" in "/$original" ||
                        "/build/classes/groovy/main/" in "/$original" ||
                        "/build/resources/main/" in "/$original" ||
                        original.startsWith("build/classes/") ||
                        original.startsWith("build/resources/main/") ||
                        "/target/classes/" in "/$original" ||
                        original.startsWith("target/classes/") ||
                        "/src/main/resources/" in "/$original" ||
                        original.startsWith("src/main/resources/") ||
                        original.startsWith("META-INF/") ||
                        original.startsWith("assets/") ||
                        original.startsWith("data/") ||
                        lower == "fabric.mod.json" || lower == "pack.mcmeta" || lower == "mcmod.info"
                    )
                    if (!isClass && !isResource) continue
                    if (entry.size > 100L * 1024L * 1024L) error("Файл внутри ZIP превышает лимит 100 МБ: $original")
                    if (selected.putIfAbsent(outputName, entry) == null) {
                        if (isClass) classCount++ else resourceCount++
                    }
                }

                modMetadataFound = selected.keys.any { it.equals("fabric.mod.json", true) || it.equals("META-INF/mods.toml", true) || it.equals("META-INF/neoforge.mods.toml", true) || it.equals("mcmod.info", true) }
                if (classCount == 0) {
                    error("В ZIP не найдены готовые .class-файлы. Эта функция упаковывает уже скомпилированные классы; ZIP только с .java пока нужно собирать через облачную сборку.")
                }

                val manifest = Manifest().apply {
                    mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"
                    mainAttributes[Attributes.Name("Created-By")] = "JarBuilder"
                }
                JarOutputStream(FileOutputStream(outputJar), manifest).use { jar ->
                    val buffer = ByteArray(8192)
                    for ((name, entry) in selected) {
                        jar.putNextEntry(JarEntry(name))
                        zip.getInputStream(entry).use { input ->
                            var entryBytes = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                entryBytes += count
                                expandedBytes += count
                                if (entryBytes > 100L * 1024L * 1024L) error("Распакованный файл превышает лимит 100 МБ: $name")
                                if (expandedBytes > 1024L * 1024L * 1024L) error("Общий распакованный размер превышает лимит 1 ГБ.")
                                jar.write(buffer, 0, count)
                            }
                        }
                        jar.closeEntry()
                    }
                }
            }

            ZipFile(outputJar).use { jar ->
                val verified = jar.entries().asSequence().count { !it.isDirectory }
                if (verified == 0) error("Получился пустой JAR.")
            }
            pendingJar = outputJar
            saveBuildHistory("Успешно", queryName(uri), "Офлайн упаковано: $classCount классов, $resourceCount ресурсов; metadata=$modMetadataFound")
            log("ОФЛАЙН JAR ГОТОВ\n\nКлассов: $classCount\nРесурсов: $resourceCount\nМетаданные мода: ${if (modMetadataFound) "найдены" else "не найдены"}\nРаспакованный объём: ${readableSize(expandedBytes)}\nJAR: ${outputJar.name}\n\nВажно: Gradle и Loom remap не запускались. Упакованы уже скомпилированные классы.\nВыбери место сохранения.")
            val save = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/java-archive"
                putExtra(Intent.EXTRA_TITLE, outputJar.name)
            }
            runOnUiThread { startActivityForResult(save, 6) }
        } catch (e: Exception) {
            val failure = e.message?.take(500) ?: e.javaClass.simpleName
            saveBuildHistory("Ошибка", queryName(uri), failure)
            log(buildErrorReport("ЛОКАЛЬНАЯ УПАКОВКА", failure))
        } finally {
            sourceZip.delete()
        }
    }

    private fun securityCheck(uri: Uri) {
        Thread { securityCheckWorker(uri) }.start()
    }

    private fun securityCheckWorker(uri: Uri) {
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
        Thread { compareArchivesWorker() }.start()
    }

    private fun compareArchivesWorker() {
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


    private fun buildErrorReport(stage: String, raw: String): String {
        val message = raw.trim().ifBlank { "Неизвестная ошибка" }
        val lower = message.lowercase()
        val lines = message.lines()
        val primary = lines.firstOrNull { line ->
            val item = line.trim().lowercase()
            item.isNotBlank() && (
                " error:" in item || item.startsWith("e: ") || item.startsWith("* what went wrong:") ||
                "could not " in item || "failed " in item || "exception" in item ||
                "cannot " in item || "no such " in item || "not found" in item
            )
        }?.trim()?.take(700) ?: lines.firstOrNull { it.isNotBlank() }?.trim()?.take(700) ?: "Не удалось определить строку ошибки"

        val locationMatch = Regex("""([A-Za-z0-9_./\\\\-]+\\.(?:java|kt|gradle|kts)):(\\d+)(?::(\\d+))?""")
            .find(message)
        val location = locationMatch?.let {
            val column = it.groupValues.getOrNull(3).orEmpty()
            "Файл: \${it.groupValues[1]}, строка \${it.groupValues[2]}" +
                if (column.isNotBlank()) ", столбец $column" else ""
        } ?: "Файл и строка в логе не указаны."

        val advice = when {
            "could not find method" in lower || "unknown property" in lower ->
                "Gradle не распознал настройку или метод. Открой указанный build.gradle/build.gradle.kts, проверь название свойства и используй синтаксис именно для своей версии Gradle/плагина. Не вставляй Kotlin DSL-синтаксис в build.gradle и Groovy-синтаксис в build.gradle.kts."
            "plugin" in lower && ("was not found" in lower || "not found in any of the following sources" in lower || "unknown plugin" in lower) ->
                "Не найден Gradle-плагин. Проверь plugins { id(...) version ... }, settings.gradle(.kts) и pluginManagement.repositories. Укажи существующую версию плагина и репозитории Gradle Plugin Portal/Maven, не меняя версию наугад."
            "could not resolve all files" in lower || "could not resolve" in lower || "could not find" in lower || "failed to resolve" in lower ->
                "Не разрешилась зависимость. Найди координаты group:artifact:version в строке ошибки; проверь опечатку и наличие версии в mavenCentral(), Fabric Maven или другом нужном репозитории. Если ошибка про сеть/timeout — повтори при стабильном интернете."
            ("package " in lower && " does not exist" in lower) || "cannot find symbol" in lower || "unresolved reference" in lower ->
                "Не найден класс/пакет. Проверь импорт и добавь именно ту библиотеку/API, которой принадлежит класс. Для Minecraft/Fabric проверь совместимость версии Minecraft, Fabric Loader, Fabric API и Loom; обычный JAR без нужного Minecraft classpath проблему не решит."
            "namespace not specified" in lower ->
                "В модуле Android Gradle Plugin не задан namespace. Добавь namespace = \"имя.пакета\" в блок android { } файла build.gradle.kts (или namespace \"имя.пакета\" для Groovy)."
            "manifest merger failed" in lower || "manifest merger" in lower ->
                "Конфликт AndroidManifest.xml. Открой секцию Merging Errors в логе, исправь указанный атрибут/компонент или добавь tools:replace только для реально конфликтующего атрибута."
            "duplicate class" in lower ->
                "Один и тот же класс попал в classpath дважды. Удали или исключи одну из дублирующих зависимостей; проверь версии библиотек и транзитивные зависимости."
            "duplicate resources" in lower || "more than one file was found with os independent path" in lower ->
                "Два ресурса имеют одинаковый путь. Найди оба файла в зависимостях или src/main/resources и оставь один; для META-INF лицензий/служебных файлов настрой packaging.resources.excludes."
            "unsupported class file major version" in lower || "class file has wrong version" in lower || "incompatible version of kotlin" in lower ->
                "Несовместимая версия Java/Kotlin. Сверь JDK, Gradle, Android Gradle Plugin/Kotlin plugin и targetCompatibility. Не понижай target, если зависимость уже собрана более новой Java."
            "source option" in lower || "target option" in lower || "invalid source release" in lower || ("release version" in lower && "not supported" in lower) ->
                "Выбран неподдерживаемый уровень Java. Установи JDK нужной версии и согласуй sourceCompatibility, targetCompatibility и toolchain."
            "public class" in lower && "should be declared" in lower ->
                "Имя файла не совпадает с именем public-класса. Переименуй .java-файл в точное имя public-класса."
            "already defined" in lower || "redeclaration" in lower ->
                "Объявление повторяется. Удали повторный класс/метод/переменную либо исправь конфликтующий пакет."
            "outofmemoryerror" in lower || "java heap space" in lower || "not enough memory" in lower ->
                "Не хватило памяти сборщику. Закрой тяжёлые приложения, уменьши параллельность Gradle и повтори сборку. Не увеличивай heap выше доступной памяти устройства/runner."
            "permission denied" in lower || "operation not permitted" in lower ->
                "Нет прав на файл или запуск скрипта. Проверь права доступа; для gradlew в Linux runner нужен chmod +x gradlew. Не меняй права всему проекту."
            "timed out" in lower || "unknownhost" in lower || "network is unreachable" in lower || "connection reset" in lower ->
                "Сетевая ошибка загрузки зависимости. Проверь интернет и адрес Maven-репозитория, затем повтори сборку. Если ошибка повторяется — проверь доступность репозитория."
            "401" in lower || "bad credentials" in lower ->
                "GitHub отклонил авторизацию. Проверь токен, срок его действия и доступ к нужному репозиторию."
            "403" in lower || "resource not accessible" in lower ->
                "GitHub запретил действие из-за прав. Проверь Repository permissions, разрешение Actions и scopes токена (для приватного репозитория — repo и workflow)."
            "no production jar" in lower || "remapjar" in lower || "jar-артефакт не найден" in lower ->
                "Production JAR не создан. Для Fabric Loom проверь задачу remapJar и результат в build/libs/. Не используй *-dev.jar, *-sources.jar или *-javadoc.jar."
            "исходники .java" in lower || "no java source" in lower ->
                "В архиве нет исходников .java. Упакуй корень проекта вместе с src/main/java; не выбирай только папку build/."
            "zip" in lower && ("invalid" in lower || "end header" in lower || "unexpected end" in lower || "malformed" in lower) ->
                "ZIP/JAR повреждён или не полностью скачан. Создай архив заново и проверь, что он открывается архиватором."
            "javax.lang.model" in lower || "sourceversion" in lower || "no class def found" in lower ->
                "Встроенный Android-компилятор не предоставляет часть API полного JDK. Для такого проекта используй облачную Gradle-сборку; проверь JDK и зависимости."
            else ->
                "Автоизменение исходников не выполнялось: по одному фрагменту лога нельзя безопасно менять код. Смотри первую причину и файл/строку ниже. Если это Fabric-мод с net.minecraft.*, выбирай облачную Gradle/Loom-сборку, а не упаковку готовых классов."
        }

        return "ДИАГНОСТИКА ОШИБКИ · $stage\n\nПЕРВАЯ ПРИЧИНА\n$primary\n\nГДЕ ИСПРАВЛЯТЬ\n$location\n\nЧТО ИМЕННО СДЕЛАТЬ\n$advice\n\nАВТОИСПРАВЛЕНИЕ\nБезопасное автоматическое исправление для этой ошибки не определено — исходники не изменялись.\n\nПОЛНЫЙ ФРАГМЕНТ ЛОГА\n\${message.takeLast(9000)}"
    }

    private fun log(message: String) {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            runOnUiThread { log(message) }
            return
        }
        if (::logView.isInitialized) logView.text = message
    }
}
