# Palmstay for Android

The build packages the production React app in a WebView. Android serves resources from APK assets at a fixed local origin. The host blocks network loads, external navigation, file access and content URLs. The system document picker handles manual JSON transfers.

- **MainActivity.java** handles local assets, print, clipboard, the Android file picker and the PalmstayDevice bridge. Storage jobs run on a serial background executor. Java passes only numeric request IDs and results to JavaScript callbacks. Backup text crosses the bridge in short chunks.
- **Hotel.java** and **Json.java** validate stored data, historical quote arithmetic, room conflicts and inventory. The shared app in **src/model.ts** handles quoting, booking edits and import validation.
- **Storage.java** syncs a temporary file before replacing the private JSON. It rotates two SQLite snapshots in one transaction. Chunked rows keep large backups within Android cursor limits. If mirroring fails, the app keeps the JSON and warns the user.

## Build

Run `npm ci` with Node 24. Use Linux with JDK 21, zip, unzip, Android SDK Platform 36 and Build Tools 35.0.0. Run from the repository root with a private keystore containing alias **palmstay**. Use the same password for the keystore and key.

~~~sh
export ANDROID_HOME="$HOME/Android/Sdk"
export PALMSTAY_KEYSTORE="$HOME/.palmstay-signing/palmstay.p12"
export PALMSTAY_PASS_FILE="$HOME/.palmstay-signing/pass"
./android/build.sh
~~~

The build script links the Android resources and media, compiles the Java host, aligns and signs the APK and checks the signature. Output is **android/build/Palmstay.apk**.

For a separate installation with a new signing identity, generate your own key before building. Keep the password and key private and back them up securely. A new signer cannot update an installation made with a different key.

~~~sh
(
  set -eu
  umask 077
  mkdir -p "$HOME/.palmstay-signing"
  test ! -e "$PALMSTAY_PASS_FILE" && test ! -e "$PALMSTAY_KEYSTORE" || exit 1
  openssl rand -hex 32 > "$PALMSTAY_PASS_FILE"
  keytool -genkeypair -keystore "$PALMSTAY_KEYSTORE" \
    -storepass:file "$PALMSTAY_PASS_FILE" -storetype PKCS12 \
    -alias palmstay -keyalg RSA -keysize 3072 -validity 12000 \
    -dname "CN=Palmstay Android"
)
~~~

For updates, increment **versionCode** and update **versionName** in AndroidManifest.xml. Keep the same signing key and package ID. Export a backup before updating. See the [upgrade instructions](../README.md).

## Verify

After building, run **python3 android/test.py** with Python 3.11 or later and curl. The first run downloads pinned Robolectric, Android runtime and test libraries into the ignored build folder. The runner checks SHA-256 digests and runs JUnit with local dependencies. The test runtime loads resources from the APK and runs the Java source compiled for the test JVM.

Run `node android/check.mjs` with Playwright and Chromium installed. It exercises the signed APK's bundled assets using a simulated Android interface. Run `npm test` and `npm run e2e` for the shared app.

For device verification, use a test handset and `adb install -r android/build/Palmstay.apk`. Check both upgrade paths, offline startup, calendar filtering, restart persistence, print, document pickers, keyboard, Back and rotation. Use disposable bookings for recovery checks.
