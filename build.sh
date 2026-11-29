#!/usr/bin/env bash
# =============================================================================
# ToneCraft — reproducible build script (git-bash / MSYS on Windows)
# Pipeline: gen_icons -> aapt2 compile/link -> javac 2-stage (stubs isolated)
#           -> d8 -> zipalign -> apksigner (v2+v3) -> dexdump audit -> sha256
# Output:   release/ToneCraft.apk
# =============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cygpath -m "$SCRIPT_DIR" 2>/dev/null || echo "$SCRIPT_DIR")"

SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-C:/Users/25451/AppData/Local/Android/Sdk}}"
BT="$SDK/build-tools/37.0.0"
ANDROID_JAR="$SDK/platforms/android-37.0/android.jar"

JAVA_HOME="${JAVA_HOME:-C:/Program Files/Android/Android Studio/jbr}"
if [ ! -x "$JAVA_HOME/bin/javac.exe" ]; then
  JAVA_HOME="$(dirname "$(dirname "$(which javac)")")"
fi
JAVA="$JAVA_HOME/bin/java.exe"
JAVAC="$JAVA_HOME/bin/javac.exe"
JAR="$JAVA_HOME/bin/jar.exe"
KEYTOOL="$JAVA_HOME/bin/keytool.exe"

AAPT2="$BT/aapt2.exe"
ZIPALIGN="$BT/zipalign.exe"
DEXDUMP="$BT/dexdump.exe"
D8_JAR="$BT/lib/d8.jar"
APKSIGNER_JAR="$BT/lib/apksigner.jar"

PY="${PYTHON:-C:/Users/25451/AppData/Local/Programs/Python/Python312/python.exe}"

KS="$ROOT/keystore/release.jks"
KS_ALIAS="tonecraft"
KS_PASS="tonecraft_release_key"

APP_SRC="$ROOT/app/src/main"
OUT="$ROOT/out"
RELEASE="$ROOT/release"

for f in "$ANDROID_JAR" "$AAPT2" "$ZIPALIGN" "$DEXDUMP" "$D8_JAR" "$APKSIGNER_JAR" \
         "$JAVA" "$JAVAC" "$JAR" "$KEYTOOL" "$PY"; do
  [ -e "$f" ] || { echo "MISSING: $f" >&2; exit 1; }
done

echo "== [1/8] generating launcher icons"
"$PY" "$ROOT/scripts/gen_icons.py"

echo "== [2/8] clean out/"
rm -rf "$OUT"
mkdir -p "$OUT/stubs" "$OUT/classes" "$OUT/dex" "$RELEASE"

echo "== [3/8] aapt2 compile + link"
"$AAPT2" compile --dir "$APP_SRC/res" -o "$OUT/res.zip"
"$AAPT2" link -o "$OUT/base.apk" \
  --manifest "$APP_SRC/AndroidManifest.xml" \
  -I "$ANDROID_JAR" \
  --min-sdk-version 28 --target-sdk-version 37 \
  --version-code 1 --version-name 1.0.0 \
  -A "$APP_SRC/assets" \
  "$OUT/res.zip"

echo "== [4/8] javac Stage 1 (Xposed API 82 stubs -> out/stubs)"
( cd "$ROOT" \
  && find app/src/stubs/java -name '*.java' | sed 's/^/"/; s/$/"/' > out/stub_sources.txt \
  && "$JAVAC" -encoding UTF-8 --release 17 \
       -classpath "$ANDROID_JAR" \
       -d "$OUT/stubs" \
       @out/stub_sources.txt )

echo "== [4/8] javac Stage 2 (module sources -> out/classes)"
( cd "$ROOT" \
  && find app/src/main/java -name '*.java' | sed 's/^/"/; s/$/"/' > out/app_sources.txt \
  && "$JAVAC" -encoding UTF-8 --release 17 -Xlint:unchecked \
       -classpath "$ANDROID_JAR;$OUT/stubs" \
       -d "$OUT/classes" \
       @out/app_sources.txt )

echo "== [5/8] d8 (module classes only)"
"$JAR" cf "$OUT/module-classes.jar" -C "$OUT/classes" .
"$JAVA" -cp "$D8_JAR" com.android.tools.r8.D8 \
  --release --min-api 28 \
  --lib "$ANDROID_JAR" \
  --output "$OUT/dex" \
  "$OUT/module-classes.jar"

echo "== [6/8] add classes.dex & zipalign"
"$PY" - "$OUT/base.apk" "$OUT/dex/classes.dex" <<'PYEOF'
import sys, zipfile
apk, dex = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, "a", compression=zipfile.ZIP_DEFLATED) as z:
    z.write(dex, "classes.dex")
print("classes.dex injected into", apk)
PYEOF

"$ZIPALIGN" -f 4 "$OUT/base.apk" "$OUT/aligned.apk"

echo "== [7/8] keystore & apksigner (v2+v3)"
mkdir -p "$ROOT/keystore"
if [ ! -f "$KS" ]; then
  "$KEYTOOL" -genkeypair -v -keystore "$KS" -alias "$KS_ALIAS" \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$KS_PASS" -keypass "$KS_PASS" \
    -dname "CN=ToneCraft, OU=NothingTools, O=rtzhang, C=CN"
fi

"$JAVA" -jar "$APKSIGNER_JAR" sign \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --ks "$KS" --ks-key-alias "$KS_ALIAS" \
  --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
  --out "$RELEASE/ToneCraft.apk" \
  "$OUT/aligned.apk"

"$JAVA" -jar "$APKSIGNER_JAR" verify --verbose "$RELEASE/ToneCraft.apk"

echo "== [8/8] aapt2 badging & dexdump audit"
"$AAPT2" dump badging "$RELEASE/ToneCraft.apk" > "$OUT/badging.txt" || true
grep -E "package:|application-label|sdkVersion|targetSdkVersion|launchable-activity" "$OUT/badging.txt" || true

"$PY" - "$RELEASE/ToneCraft.apk" "$OUT/dex_check" <<'PYEOF'
import sys, zipfile, os
apk, dest = sys.argv[1], sys.argv[2]
os.makedirs(dest, exist_ok=True)
with zipfile.ZipFile(apk) as z:
    z.extract("classes.dex", dest)
print("classes.dex size:", os.path.getsize(os.path.join(dest, "classes.dex")), "bytes")
PYEOF

"$DEXDUMP" "$OUT/dex_check/classes.dex" > "$OUT/dexdump.txt"
grep "Class descriptor" "$OUT/dexdump.txt" | sed "s/.*'\(.*\)'.*/\1/" > "$OUT/dex_classes.txt"

REQUIRED_CLASSES=(
  "Lio/github/rtzhang/tonecraft/MainHook;"
  "Lio/github/rtzhang/tonecraft/MainActivity;"
  "Lio/github/rtzhang/tonecraft/StatusProvider;"
  "Lio/github/rtzhang/tonecraft/config/ToneCraftConfig;"
  "Lio/github/rtzhang/tonecraft/audio/AacDirectEngine;"
  "Lio/github/rtzhang/tonecraft/audio/DynamicsEngine;"
  "Lio/github/rtzhang/tonecraft/hook/SystemAudioHook;"
  "Lio/github/rtzhang/tonecraft/hook/SceneServiceHook;"
  "Lio/github/rtzhang/tonecraft/hook/ConfigBridge;"
  "Lio/github/rtzhang/tonecraft/ui/UiTheme;"
)

for cls in "${REQUIRED_CLASSES[@]}"; do
  if grep -q "^${cls}$" "$OUT/dex_classes.txt"; then
    echo "  OK   class in dex: $cls"
  else
    echo "  FAIL missing class: $cls" >&2
    exit 1
  fi
done

if grep -q "^Lde/robv/android/xposed" "$OUT/dex_classes.txt"; then
  echo "  FAIL Xposed stub classes leaked into classes.dex" >&2
  exit 1
else
  echo "  OK   de/robv/android/xposed stub definitions in dex: 0 matches"
fi

SHA=$(sha256sum "$RELEASE/ToneCraft.apk" | awk '{print $1}')
echo "$SHA  ToneCraft.apk" > "$RELEASE/ToneCraft.apk.sha256"
echo "  APK   : $RELEASE/ToneCraft.apk"
echo "  SHA256: $SHA"
echo "== build complete =="
