#!/usr/bin/env bash
# Linux, JDK 17+, Android SDK platform 36 and build-tools 35.0.0.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?Point ANDROID_HOME at your Android SDK}"
: "${PALMSTAY_KEYSTORE:?Set PALMSTAY_KEYSTORE to a private signing keystore outside this project}"
: "${PALMSTAY_PASS_FILE:?Set PALMSTAY_PASS_FILE to the corresponding password file}"
bt="$(realpath "${BUILD_TOOLS:-$ANDROID_HOME/build-tools/35.0.0}")"
sdk="$(realpath "${ANDROID_JAR:-$ANDROID_HOME/platforms/android-36/android.jar}")"
test -f "$PALMSTAY_KEYSTORE" && test -f "$PALMSTAY_PASS_FILE" || { echo "Missing signing files" >&2; exit 1; }
npm run build
out="$PWD/android/build"
mkdir -p "$out"
work="$(mktemp -d "$out/run-XXXXXX")"
trap 'rm -rf -- "$work"' EXIT
mkdir -p "$work"/{classes,dex,res/mipmap-xxxhdpi,assets/www}
cp -R dist/. "$work/assets/www/"
# WebView gets content directly from the APK. There is no network or service worker.
rm -f "$work/assets/www/sw.js"
cp -R android/res/. "$work/res/"
cp public/icon-192.png "$work/res/mipmap-xxxhdpi/launcher.png"
"$bt/aapt2" compile --dir "$work/res" -o "$work/resources.zip"
"$bt/aapt2" link -o "$work/app.apk" -I "$sdk" --manifest android/AndroidManifest.xml \
  -A "$work/assets" "$work/resources.zip"
java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -source 8 -target 8 -Xlint:-options \
  -bootclasspath "$sdk:$bt/core-lambda-stubs.jar" -d "$work/classes" android/src/*.java
"$bt/d8" --lib "$sdk" --min-api 28 --output "$work/dex" "$work/classes"/com/itzaiguy/palmstay/*.class
(cd "$work/dex" && zip -q -0 "$work/app.apk" classes.dex)
"$bt/zipalign" -f 4 "$work/app.apk" "$work/aligned.apk"
"$bt/apksigner" sign --ks "$PALMSTAY_KEYSTORE" --ks-key-alias palmstay \
  --ks-pass "file:$PALMSTAY_PASS_FILE" --v4-signing-enabled false \
  --out "$work/Palmstay.apk" "$work/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs "$work/Palmstay.apk"
"$bt/zipalign" -c 4 "$work/Palmstay.apk"
mv "$work/Palmstay.apk" "$out/Palmstay.apk"
echo "Built $out/Palmstay.apk"
