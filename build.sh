#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="/home/antigravity/gamecool-app"
BUILD_DIR="$PROJECT_DIR/build"
SDK_DIR="/opt/android-sdk"
BUILD_TOOLS="$SDK_DIR/build-tools/35.0.0"
PLATFORM_JAR="$SDK_DIR/platforms/android-35/android.jar"

rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/gen" "$BUILD_DIR/classes" "$BUILD_DIR/dex" "$BUILD_DIR/res_compiled"

echo "1) Compiling resources with aapt2..."
"$BUILD_TOOLS/aapt2" compile --dir "$PROJECT_DIR/res" -o "$BUILD_DIR/res_compiled.zip"

echo "2) Linking resources and generating R.java..."
"$BUILD_TOOLS/aapt2" link \
  -o "$BUILD_DIR/unaligned.apk" \
  -I "$PLATFORM_JAR" \
  --manifest "$PROJECT_DIR/AndroidManifest.xml" \
  --java "$BUILD_DIR/gen" \
  --auto-add-overlay \
  "$BUILD_DIR/res_compiled.zip"

echo "3) Compiling Java sources..."
mapfile -t JAVA_FILES < <(find "$PROJECT_DIR/src" "$BUILD_DIR/gen" -name '*.java' | sort)
javac --release 11 \
  -encoding UTF-8 \
  -cp "$PLATFORM_JAR" \
  -d "$BUILD_DIR/classes" \
  "${JAVA_FILES[@]}"

echo "4) Converting bytecode to DEX with d8..."
mapfile -t CLASS_FILES < <(find "$BUILD_DIR/classes" -name '*.class' | sort)
"$BUILD_TOOLS/d8" \
  --lib "$PLATFORM_JAR" \
  --min-api 26 \
  --output "$BUILD_DIR/dex" \
  "${CLASS_FILES[@]}"

echo "5) Packaging classes.dex into APK..."
cp "$BUILD_DIR/unaligned.apk" "$BUILD_DIR/with_dex.apk"
(cd "$BUILD_DIR/dex" && zip -qj "$BUILD_DIR/with_dex.apk" classes.dex)

echo "6) Aligning APK with zipalign..."
"$BUILD_TOOLS/zipalign" -f -p 4 "$BUILD_DIR/with_dex.apk" "$BUILD_DIR/aligned.apk"

KEYSTORE="${KEYSTORE_PATH:-$PROJECT_DIR/gamecool-release.jks}"
KS_PASS="${KEYSTORE_PASS:?Set KEYSTORE_PASS environment variable before signing}"
if [ ! -f "$KEYSTORE" ]; then
  echo "7) Generating signing keystore..."
  keytool -genkeypair \
    -v \
    -keystore "$KEYSTORE" \
    -storepass "$KS_PASS" \
    -keypass "$KS_PASS" \
    -alias gamecool \
    -keyalg RSA \
    -keysize 2048 \
    -validity 10000 \
    -dname "CN=GameCool,O=GameCool,C=IQ" >/dev/null 2>&1
fi

echo "8) Signing APK with apksigner (v1 + v2 + v3)..."
OUT_APK="$PROJECT_DIR/GameCool.apk"
"$BUILD_TOOLS/apksigner" sign \
  --ks "$KEYSTORE" \
  --ks-pass "pass:$KS_PASS" \
  --key-pass "pass:$KS_PASS" \
  --ks-key-alias gamecool \
  --v1-signing-enabled true \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out "$OUT_APK" \
  "$BUILD_DIR/aligned.apk"

echo "9) Build succeeded: $OUT_APK"
ls -lh "$OUT_APK"
