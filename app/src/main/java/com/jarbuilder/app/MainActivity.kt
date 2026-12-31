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
        tools.addView(toolRow("07", "Офлайн-сборка мода из build", "Упаковать build/classes + ресурсы Fabric / Forge / NeoForge без интернета") { pick(7) })
        tools.addView(toolRow("08", "Резервные копии проектов", "Сохранить ZIP проекта и восстановить его позже") { backupDialog() })
        tools.addView(toolRow("09", "Компиляция Java офлайн", "Скомпилировать .java из ZIP и собрать JAR") { pick(9) })
        tools.addView(toolRow("10", "Собрать мод из ZIP телефона", "Загрузить исходники и собрать Gradle-мод") { pick(11) })
        root.addView(tools)

        root.addView(text("Журнал", 18f, fg, true).apply { setPadding(0, dp(24), 0, dp(12)) })
        logView = text("Ожидание действий…", 12f, muted).apply {
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = shape(panel2, 14)
            setTextIsSelectable(true)
        }
        root.addView(logView)
        root.addView(text("JARBUILDER  •  VERSION 0.3.7  •  ANDROID 10+", 10f, muted, true).apply {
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
            addView(text("ZIP загрузится в новый приватный репозиторий GitHub. Поддерживаются Gradle и Maven; Java выбирается по настройкам проекта и версии Minecraft. Нужен classic token со scopes repo и workflow. Архив до 20 МБ. Токен не сохраняется приложением.", 12f, muted))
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
                runOnUiThread { log("Исходники загружены в приватный репозиторий $fullName. Запускаю Gradle…") }
                githubRequestJson("https://api.github.com/repos/$fullName/actions/workflows/build-mod.yml/dispatches", token, "POST", JSONObject().put("ref", defaultBranch), true)
                var runId = 0L
                for (i in 0 until 40) {
                    Thread.sleep(3000)
                    val runs = githubGetJson("https://api.github.com/repos/$fullName/actions/workflows/build-mod.yml/runs?event=workflow_dispatch&per_page=5", token).optJSONArray("workflow_runs") ?: continue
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
                if (finalRun.optString("conclusion") != "success") error("Gradle завершился: " + finalRun.optString("conclusion") + ". Репозиторий: $fullName")
                val artifacts = githubGetJson("https://api.github.com/repos/$fullName/actions/runs/$runId/artifacts", token).optJSONArray("artifacts") ?: error("Список артефактов пуст")
                var artifactUrl = ""
                for (i in 0 until artifacts.length()) { val a = artifacts.optJSONObject(i)
                    if (a.optString("name") == "Minecraft-mod-JAR" && !a.optBoolean("expired")) { artifactUrl = a.optString("archive_download_url"); break }
                }
                if (artifactUrl.isBlank()) error("Production JAR не найден. Репозиторий: $fullName")
                val resultJar = extractFirstJar(downloadArtifactZip(artifactUrl, token))
                pendingJar = resultJar; zip.delete()
                runOnUiThread {
                    log("СБОРКА УСПЕШНА: " + resultJar.name + ". Репозиторий: $fullName. Выбери место сохранения JAR.")
                    val save = Intent(Intent.ACTION_CREATE_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "application/java-archive"; putExtra(Intent.EXTRA_TITLE, resultJar.name) }
                    startActivityForResult(save, 6)
                }
            } catch (e: Exception) {
                val message = e.message ?: e.javaClass.simpleName
                runOnUiThread { log("ОШИБКА СБОРКИ: $message") }
            }
        }.start()
    }

    private fun githubRequestJson(url: String, token: String, method: String, body: JSONObject, allowEmpty: Boolean = false): JSONObject {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 30000; readTimeout = 60000; doOutput = true
            setRequestProperty("Accept", "application/vnd.github+json"); setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28"); setRequestProperty("Content-Type", "application/json")
        }
        try {
            c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode; val stream = if (code in 200..299) c.inputStream else c.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) error("GitHub API HTTP $code: $raw")
            return if (raw.isBlank() && allowEmpty) JSONObject() else JSONObject(raw)
        } finally { c.disconnect() }
    }

    private fun putGitHubContent(repository: String, path: String, base64: String, token: String, message: String, branch: String) {
        val body = JSONObject().put("message", message).put("content", base64).put("branch", branch)
        githubRequestJson("https://api.github.com/repos/$repository/contents/$path", token, "PUT", body)
    }

    private val privateModWorkflow = """
name: Private Minecraft mod build
on:
  workflow_dispatch:
jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - name: Unpack source
        run: |
          mkdir -p project output
          unzip -q mod-source.zip -d project
      - name: Locate project and detect Java
        id: project
        shell: bash
        run: |
          set -euo pipefail
          ROOT=""
          WRAPPER="$(find project -type f -name gradlew -print -quit)"
          SETTINGS="$(find project -type f \( -name settings.gradle -o -name settings.gradle.kts \) -print -quit)"
          POM="$(find project -type f -name pom.xml -print -quit)"
          BUILD="$(find project -type f \( -name build.gradle -o -name build.gradle.kts \) -print -quit)"
          if [ -n "${'$'}WRAPPER" ]; then ROOT="$(dirname "${'$'}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: ${'
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER" ]; then ROOT="$(dirname "${'$'}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER" ]; then ROOT="$(dirname "${'$'}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          GRADLE_VERSION=8.14
          if [ "${'
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER" ]; then ROOT="$(dirname "${'$'}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" = "25" ]; then GRADLE_VERSION=9.2.1; fi
          echo "gradle=${'
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER" ]; then ROOT="$(dirname "${'$'}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GRADLE_VERSION" >> "${'
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER" ]; then ROOT="$(dirname "${'$'}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER" ]; then ROOT="$(dirname "${'$'}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.gradle }}
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER" ]; then ROOT="$(dirname "${'$'}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER" ]; then ROOT="$(dirname "${'$'}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          GRADLE_VERSION=8.14
          if [ "${'
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER" ]; then ROOT="$(dirname "${'$'}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" = "25" ]; then GRADLE_VERSION=9.2.1; fi
          echo "gradle=${'
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER" ]; then ROOT="$(dirname "${'$'}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GRADLE_VERSION" >> "${'
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER" ]; then ROOT="$(dirname "${'$'}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER" ]; then ROOT="$(dirname "${'$'}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}WRAPPER")"
          elif [ -n "${'$'}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS" ]; then ROOT="$(dirname "${'$'}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}SETTINGS")"
          elif [ -n "${'$'}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD" ]; then ROOT="$(dirname "${'$'}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}BUILD")"
          elif [ -n "${'$'}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM" ]; then ROOT="$(dirname "${'$'}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}POM")"
          else echo "Не найден Gradle или Maven проект"; exit 1
          fi
          echo "root=${'$'}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" >> "${'$'}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          JAVA_VERSION=17
          CONFIGS="$(find "${'$'}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT" -maxdepth 5 -type f \( -name gradle.properties -o -name build.gradle -o -name build.gradle.kts -o -name pom.xml \) -print)"
          if [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_25|JavaLanguageVersion\.of\(25\)|jvmToolchain\(25\)|<maven\.compiler\.(release|source)>25' ${'$'}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=25
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_21|JavaLanguageVersion\.of\(21\)|jvmToolchain\(21\)|<maven\.compiler\.(release|source)>21' ${'$'}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=21
          elif [ -n "${'$'}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS" ] && grep -Eq 'VERSION_17|JavaLanguageVersion\.of\(17\)|jvmToolchain\(17\)|<maven\.compiler\.(release|source)>17' ${'$'}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}CONFIGS; then JAVA_VERSION=17
          else
            MC_VERSION="$(grep -hE '^[[:space:]]*minecraft_version[[:space:]]*=' "${'$'}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT"/gradle.properties 2>/dev/null | head -n1 | sed -E 's/.*=[[:space:]]*["'\'']?([0-9]+\.[0-9]+(\.[0-9]+)?).*/\1/' || true)"
            if [[ "${'$'}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" == 26.* ]]; then JAVA_VERSION=25
            elif [[ "${'$'}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}MC_VERSION" =~ ^1\.(20\.[5-9]|2[1-9]\.) ]]; then JAVA_VERSION=21
            fi
          fi
          echo "java=${'$'}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION" >> "${'$'}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}GITHUB_OUTPUT"
          echo "Project root: ${'$'}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}ROOT; Java: ${'$'}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}JAVA_VERSION"
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: ${'$'}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.java }}
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: "8.14"
      - name: Build Gradle or Maven project
        shell: bash
        run: |
          set -euo pipefail
          cd "${'$'}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
}{{ steps.project.outputs.root }}"
          if [ -f pom.xml ] && [ ! -f build.gradle ] && [ ! -f build.gradle.kts ]; then
            if [ "__GRADLE_TASK__" = "build" ]; then mvn -B -DskipTests package
            else mvn -B -DskipTests __GRADLE_TASK__
            fi
          elif [ -f ./gradlew ]; then
            chmod +x ./gradlew
            ./gradlew --no-daemon __GRADLE_TASK__
          else
            gradle --no-daemon __GRADLE_TASK__
          fi
      - name: Collect production JARs
        shell: bash
        run: |
          set -euo pipefail
          find project -type f -path "*/build/libs/*.jar" ! -name "*-sources.jar" ! -name "*-dev.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          find project -type f -path "*/target/*.jar" ! -name "*-sources.jar" ! -name "*-javadoc.jar" -exec cp {} output/ \;
          test -n "$(find output -name "*.jar" -print -quit)"
      - uses: actions/upload-artifact@v4
        with:
          name: Minecraft-mod-JAR
          path: output/*.jar
          retention-days: 2
""".trimIndent()
    private fun cloudBuildDialog() {
        val repoInput = EditText(this).apply {
            hint = "owner/repository"
            setSingleLine(true)
        }
        val archiveInput = EditText(this).apply {
            hint = "Или публичная GitHub ZIP-ссылка"
            setSingleLine(true)
        }
        val refInput = EditText(this).apply {
            hint = "Ветка (main)"
            setText("main")
            setSingleLine(true)
        }
        val taskInput = EditText(this).apply {
            hint = "Gradle task (build)"
            setText("build")
            setSingleLine(true)
        }
        val tokenInput = EditText(this).apply {
            hint = "GitHub token (Actions: read/write)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine(true)
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(repoInput)
            addView(archiveInput)
            addView(refInput)
            addView(taskInput)
            addView(tokenInput)
            addView(text("Для Minecraft-модов укажи Gradle-проект с gradlew и build.gradle. Обычно задача: build. Fabric Loom создаёт production JAR через remapJar внутри build. Для приватного исходного репозитория пока не поддерживается.", 12f, muted))
            addView(text("Токен используется только для запуска сборки и не сохраняется приложением. Нужны разрешения Actions: read и write для репозитория JarBuilder.", 12f, muted))
        }
        AlertDialog.Builder(this)
            .setTitle("Облачная сборка")
            .setMessage("Укажи публичный GitHub-репозиторий или ссылку на ZIP-архив GitHub.")
            .setView(form)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Запустить", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val repository = repoInput.text.toString().trim()
                        val archiveUrl = archiveInput.text.toString().trim()
                        val ref = refInput.text.toString().trim().ifBlank { "main" }
                        val task = taskInput.text.toString().trim().ifBlank { "build" }
                        val token = tokenInput.text.toString().trim()
                        val validRepository = repository.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+"))
                        val validArchive = archiveUrl.matches(Regex("https://(github\\.com|codeload\\.github\\.com)/[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+/archive/.+"))
                        if ((!validRepository && !validArchive) ||
                            (validRepository && validArchive) ||
                            !ref.matches(Regex("[A-Za-z0-9_./-]+")) ||
                            !task.matches(Regex("[A-Za-z0-9:_-]+")) || token.isBlank()) {
                            Toast.makeText(this, "Укажи репозиторий ИЛИ ZIP-ссылку и проверь токен", Toast.LENGTH_LONG).show()
                            return@setOnClickListener
                        }
                        dialog.dismiss()
                        launchCloudBuild(repository, ref, token, archiveUrl, task)
                    }
                }
                dialog.show()
            }
    }

    private fun launchCloudBuild(repository: String, ref: String, token: String, archiveUrl: String, task: String) {
        val startedAt = System.currentTimeMillis()
        log("Запускаю сборку $repository@$ref…")
        Thread {
            try {
                val dispatchUrl = "https://api.github.com/repos/chikengangavno/JarBuilder/actions/workflows/build-java-project.yml/dispatches"
                val dispatch = (URL(dispatchUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20000
                    readTimeout = 20000
                    doOutput = true
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    setRequestProperty("Content-Type", "application/json")
                }
                val body = JSONObject().put("ref", "main").put("inputs",
                    JSONObject().put("repository", repository).put("archive_url", archiveUrl).put("ref", ref).put("task", task)).toString()
                dispatch.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val dispatchCode = dispatch.responseCode
                if (dispatchCode !in 200..299) {
                    val detail = dispatch.errorStream?.bufferedReader()?.use { it.readText() } ?: "HTTP $dispatchCode"
                    dispatch.disconnect()
                    error("GitHub не принял задачу (HTTP $dispatchCode): $detail")
                }
                dispatch.disconnect()
                runOnUiThread { log("Задача отправлена. Источник: ${if (archiveUrl.isNotBlank()) "ZIP GitHub" else repository}. Ожидаю запуск…") }

                val workflowRunsUrl = "https://api.github.com/repos/chikengangavno/JarBuilder/actions/workflows/build-java-project.yml/runs?event=workflow_dispatch&per_page=10"
                var runId: Long? = null
                var runData: JSONObject? = null
                for (attempt in 0 until 40) {
                    Thread.sleep(3000)
                    val runs = githubGetJson(workflowRunsUrl, token).optJSONArray("workflow_runs") ?: continue
                    for (i in 0 until runs.length()) {
                        val candidate = runs.optJSONObject(i) ?: continue
                        val created = runCatching { Instant.parse(candidate.optString("created_at")).toEpochMilli() }.getOrDefault(0L)
                        if (created >= startedAt - 15000L) {
                            runId = candidate.optLong("id")
                            runData = candidate
                            break
                        }
                    }
                    if (runId != null) break
                }
                val foundRunId = runId ?: error("Не удалось найти запущенную задачу. Проверь разрешение Actions: read.")
                runOnUiThread { log("Сборка #$foundRunId выполняется…") }

                var completed = false
                for (attempt in 0 until 180) {
                    val current = githubGetJson("https://api.github.com/repos/chikengangavno/JarBuilder/actions/runs/$foundRunId", token)
                    val status = current.optString("status")
                    if (status == "completed") {
                        runData = current
                        completed = true
                        break
                    }
                    if (attempt % 5 == 0) runOnUiThread { log("Сборка #$foundRunId: $status…") }
                    Thread.sleep(3000)
                }
                if (!completed) error("Сборка выполняется слишком долго. Её можно проверить в GitHub Actions, запуск #$foundRunId.")
                val finalRun = runData ?: JSONObject()
                if (finalRun.optString("conclusion") != "success") {
                    error("Сборка завершилась со статусом: ${finalRun.optString("conclusion")}. Открой журнал GitHub Actions для подробностей.")
                }

                val artifacts = githubGetJson("https://api.github.com/repos/chikengangavno/JarBuilder/actions/runs/$foundRunId/artifacts", token)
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
                saveBuildHistory("Успешно", if (archiveUrl.isNotBlank()) archiveUrl else repository, jarFile.name)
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
                saveBuildHistory("Ошибка", if (archiveUrl.isNotBlank()) archiveUrl else repository, failure)
                runOnUiThread { log("ОШИБКА ОБЛАЧНОЙ СБОРКИ\n\n${failure}") }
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

    private fun extractFirstJar(archive: File): File {
        val output = File(cacheDir, "JarBuilder-result.jar")
        var found = false
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.substringAfterLast('/')
                if (!entry.isDirectory && name.endsWith(".jar", ignoreCase = true) && name.isNotBlank()) {
                    FileOutputStream(output).use { out -> zip.copyTo(out) }
                    found = true
                    break
                }
                zip.closeEntry()
            }
        }
        if (!found) error("В артефакте нет файла JAR.")
        ZipFile(output).use { it.entries() }
        return output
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

    private fun compileJavaProject(uri: Uri) {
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
                    val isLibrary = lower.endsWith(".jar") &&
                        (lower.startsWith("libs/") || lower.startsWith("lib/") ||
                         "/libs/" in "/$lower" || "/lib/" in "/$lower" || !name.contains("/"))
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

            if (sourceFiles.isEmpty()) error("В ZIP не найдены исходники .java. Выбери архив с Java-кодом.")
            val bootCandidates = listOf(
                System.getProperty("java.boot.class.path").orEmpty(),
                "/system/framework/core-oj.jar:/system/framework/core-libart.jar",
                "/apex/com.android.art/javalib/core-oj.jar:/apex/com.android.art/javalib/core-libart.jar"
            ).firstOrNull { candidate ->
                candidate.isNotBlank() && candidate.split(File.pathSeparator).any { File(it).exists() }
            } ?: error("Не удалось найти системные Java-классы Android. Локальная компиляция на этой версии Android пока недоступна.")

            val bootClasspath = bootCandidates.split(File.pathSeparator).filter { File(it).exists() }.joinToString(File.pathSeparator)
            if (bootClasspath.isBlank()) error("Системная Java-библиотека Android не найдена.")
            val classpath = dependencies.joinToString(File.pathSeparator) { it.absolutePath }.ifBlank { bootClasspath }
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

            runOnUiThread { log("КОМПИЛЯЦИЯ JAVA\n\nИсходников: $sourceCount\nJAR-зависимостей: $dependencyCount\n\nЗапускаю Eclipse Java Compiler…") }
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
            if (!compiled) error("Компиляция завершилась с ошибками:\n${diagnostics.toString().take(3000)}")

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
            saveBuildHistory("Успешно", queryName(uri), "Локально скомпилировано: $sourceCount исходников, $classCount классов")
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
            saveBuildHistory("Ошибка", queryName(uri), failure.take(500))
            runOnUiThread { log("ОШИБКА ЛОКАЛЬНОЙ КОМПИЛЯЦИИ\n\n${failure.take(500)}") }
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
            log("ОШИБКА ЛОКАЛЬНОЙ УПАКОВКИ\n\n$failure")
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

    private fun log(message: String) {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            runOnUiThread { log(message) }
            return
        }
        if (::logView.isInitialized) logView.text = message
    }
}
