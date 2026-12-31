#!/data/data/com.termux/files/usr/bin/bash
set -Eeuo pipefail

JOB="__JOB_DIR__"
BASE="$HOME/storage/downloads/JarBuilder/$JOB"
STATUS="$BASE/build-status.txt"
LOG="$BASE/build.log"
mkdir -p "$BASE"
echo "RUNNING" > "$STATUS"
exec > >(tee "$LOG") 2>&1
trap 'rc=$?; if [ "$rc" -ne 0 ]; then echo "FAILED:$rc" > "$STATUS"; fi' EXIT

echo "JarBuilder local Fabric builder"
echo "Target: Minecraft 26.1.2 / Fabric"
echo "Preparing Termux storage..."
if [ ! -d "$HOME/storage/downloads" ]; then
  termux-setup-storage
fi
test -d "$HOME/storage/downloads" || { echo "Termux storage permission is required"; exit 2; }

echo "Installing Java 25 and utilities..."
pkg update -y
pkg install -y openjdk-25 curl unzip
export JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v java)")")")"
export PATH="$JAVA_HOME/bin:$PATH"
java -version

GRADLE_VERSION="9.7.1"
GRADLE_HOME="$HOME/.cache/jarbuilder/gradle-$GRADLE_VERSION"
if [ ! -x "$GRADLE_HOME/bin/gradle" ]; then
  echo "Downloading Gradle $GRADLE_VERSION (cached for future builds)..."
  mkdir -p "$HOME/.cache/jarbuilder"
  curl -fL --retry 3 "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip" -o "$BASE/gradle.zip"
  unzip -q "$BASE/gradle.zip" -d "$HOME/.cache/jarbuilder"
  rm -f "$BASE/gradle.zip"
fi
GRADLE="$GRADLE_HOME/bin/gradle"

rm -rf "$BASE/unpacked"
mkdir -p "$BASE/unpacked"
unzip -q "$BASE/source.zip" -d "$BASE/unpacked"

ROOT="$(find "$BASE/unpacked" -maxdepth 7 -type f \( -name build.gradle -o -name build.gradle.kts \) -print -quit | xargs -r dirname)"
GENERATED="false"
if [ -z "$ROOT" ]; then
  ROOT="$(find "$BASE/unpacked" -maxdepth 7 -type d -path '*/src/main/java' -print -quit | sed 's#/src/main/java$##')"
  if [ -z "$ROOT" ]; then
    ROOT="$BASE/unpacked"
    mkdir -p "$ROOT/src/main/java"
    while IFS= read -r -d '' file; do
      rel="${file#"$BASE/unpacked/"}"
      case "$rel" in
        */build/*|*/.gradle/*|*/.git/*) continue ;;
      esac
      mkdir -p "$ROOT/src/main/java/$(dirname "$rel")"
      cp "$file" "$ROOT/src/main/java/$rel"
    done < <(find "$BASE/unpacked" -type f -name '*.java' -print0)
  fi
  GENERATED="true"
fi

if [ "$GENERATED" = "true" ]; then
  echo "No Gradle project found. Generating a Fabric 26.1.2 project around the supplied Java sources."
  mkdir -p "$ROOT/src/main/resources"
  cat > "$ROOT/settings.gradle" <<'EOF'
pluginManagement {
    repositories {
        maven { url = 'https://maven.fabricmc.net/' }
        gradlePluginPortal()
        mavenCentral()
    }
}
rootProject.name = 'jarbuilder-fabric-mod'
EOF
  cat > "$ROOT/gradle.properties" <<'EOF'
org.gradle.jvmargs=-Xmx2G
org.gradle.parallel=true
minecraft_version=26.1.2
loader_version=0.19.5
loom_version=1.18.2
fabric_api_version=0.155.3+26.1.2
EOF
  cat > "$ROOT/build.gradle" <<'EOF'
plugins {
    id 'net.fabricmc.fabric-loom' version '1.18.2'
    id 'maven-publish'
}
version = '1.0.0'
group = 'com.jarbuilder'
base { archivesName = 'jarbuilder-fabric-mod' }
repositories { mavenCentral() }
dependencies {
    minecraft "com.mojang:minecraft:${project.minecraft_version}"
    implementation "net.fabricmc:fabric-loader:${project.loader_version}"
    implementation "net.fabricmc.fabric-api:fabric-api:${project.fabric_api_version}"
}
java {
    toolchain { languageVersion = JavaLanguageVersion.of(25) }
}
tasks.withType(JavaCompile).configureEach {
    options.release = 25
    options.encoding = 'UTF-8'
}
EOF
  if [ ! -f "$ROOT/src/main/resources/fabric.mod.json" ]; then
    cat > "$ROOT/src/main/resources/fabric.mod.json" <<'EOF'
{
  "schemaVersion": 1,
  "id": "jarbuilder_generated",
  "version": "1.0.0",
  "name": "JarBuilder Generated Mod",
  "description": "Generated Fabric project by JarBuilder",
  "environment": "*",
  "depends": {
    "fabricloader": ">=0.19.5",
    "minecraft": "~26.1.2",
    "java": ">=25"
  }
}
EOF
  fi
  if ! grep -q '"entrypoints"' "$ROOT/src/main/resources/fabric.mod.json"; then
    ENTRY_FILE="$(grep -R -l 'implements[[:space:]].*ModInitializer' "$ROOT/src/main/java" 2>/dev/null | head -n 1 || true)"
    if [ -n "$ENTRY_FILE" ]; then
      ENTRY_CLASS="$(grep -m 1 -E 'class[[:space:]]+[A-Za-z_][A-Za-z0-9_]*' "$ENTRY_FILE" | sed -E 's/.*class[[:space:]]+([A-Za-z_][A-Za-z0-9_]*).*/\1/')"
      ENTRY_PACKAGE="$(grep -m 1 -E '^package[[:space:]]+' "$ENTRY_FILE" | sed -E 's/^package[[:space:]]+([^;]+);.*/\1/' || true)"
      ENTRY_POINT="$ENTRY_CLASS"
      [ -z "$ENTRY_PACKAGE" ] || ENTRY_POINT="$ENTRY_PACKAGE.$ENTRY_CLASS"
      sed -i "/\"environment\"/i\\  \"entrypoints\": { \"main\": [\"$ENTRY_POINT\"] }," "$ROOT/src/main/resources/fabric.mod.json"
      echo "Detected Fabric ModInitializer: $ENTRY_POINT"
    fi
  fi
else
  echo "Existing Gradle project detected: $ROOT"
  touch "$ROOT/gradle.properties"
  setprop() {
    key="$1"; value="$2"
    if grep -q "^$key=" "$ROOT/gradle.properties"; then
      sed -i "s|^$key=.*|$key=$value|" "$ROOT/gradle.properties"
    else
      echo "$key=$value" >> "$ROOT/gradle.properties"
    fi
  }
  setprop minecraft_version 26.1.2
  setprop loader_version 0.19.5
  setprop loom_version 1.18.2
  setprop fabric_api_version '0.155.3+26.1.2'
  for buildfile in "$ROOT/build.gradle" "$ROOT/build.gradle.kts"; do
    [ -f "$buildfile" ] || continue
    sed -i 's/fabric-loom/net.fabricmc.fabric-loom/g' "$buildfile"
    sed -i 's/modImplementation/implementation/g; s/modCompileOnly/compileOnly/g; s/modApi/api/g; s/remapJar/jar/g; s/VERSION_17/VERSION_25/g; s/VERSION_21/VERSION_25/g; s/LanguageVersion.of(17)/LanguageVersion.of(25)/g; s/LanguageVersion.of(21)/LanguageVersion.of(25)/g; s/release = 17/release = 25/g; s/release = 21/release = 25/g' "$buildfile"
    sed -i -E '/^[[:space:]]*mappings[[:space:]]+/d' "$buildfile"
    sed -i -E "s|(id[[:space:]]+['\"]net.fabricmc.fabric-loom['\"][[:space:]]+version[[:space:]]+)'[^'\"]+'|\\1'1.18.2'|" "$buildfile" || true
    sed -i -E 's|(id\("net.fabricmc.fabric-loom"\)[[:space:]]+version[[:space:]]+)"[^"]+"|\1"1.18.2"|' "$buildfile" || true
  done
  if [ -f "$ROOT/src/main/resources/fabric.mod.json" ]; then
    sed -i -E 's/"minecraft"[[:space:]]*:[[:space:]]*"[^"]+"/"minecraft": "~26.1.2"/' "$ROOT/src/main/resources/fabric.mod.json"
    sed -i -E 's/"fabricloader"[[:space:]]*:[[:space:]]*"[^"]+"/"fabricloader": ">=0.19.5"/' "$ROOT/src/main/resources/fabric.mod.json"
    sed -i -E 's/"java"[[:space:]]*:[[:space:]]*"[^"]+"/"java": ">=25"/' "$ROOT/src/main/resources/fabric.mod.json"
  fi
  echo "Updated common Fabric properties and legacy 26.1 build syntax where detected; custom project logic is retained."
fi

cd "$ROOT"
echo "Building locally on this Android device..."
"$GRADLE" --no-daemon --stacktrace build

JAR="$(find "$ROOT/build/libs" -maxdepth 1 -type f -name '*.jar' ! -name '*-sources.jar' ! -name '*-javadoc.jar' ! -name '*-dev.jar' -print | head -n 1)"
if [ -z "$JAR" ]; then
  echo "Gradle completed but no production JAR was found in build/libs."
  exit 3
fi
cp "$JAR" "$BASE/output.jar"
echo "SUCCESS" > "$STATUS"
echo "BUILD SUCCESSFUL: $JAR"
echo "Result copied to $BASE/output.jar"
