# Palmstay for Android

The Android host serves the compiled React app from the APK at a fixed HTTPS origin inside Android System WebView. It has no network permission. The app stores bookings in IndexedDB and uses Android's document picker, clipboard and print service. The browser service worker is disabled in the APK. A new build supplies all updated pages and images.

## Build

Use Linux with Node.js 24, JDK 17 or 21, zip, unzip, Android SDK Platform 36 and Build Tools 35.0.0. Run these commands in the repository root. Use your private signing key with alias **palmstay** and a password file readable only by the build user. Use the same password for the keystore and key.

~~~sh
npm ci
export ANDROID_HOME="$HOME/Android/Sdk"
export PALMSTAY_KEYSTORE="$HOME/.palmstay-signing/palmstay.p12"
export PALMSTAY_PASS_FILE="$HOME/.palmstay-signing/pass"
./android/build.sh
~~~

The script builds the website, compiles the Java host, packages both, aligns and signs the APK, verifies its signature and writes **android/build/Palmstay.apk**. It never generates or replaces a signing key.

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

For updates, increment **versionCode** and change **versionName** in AndroidManifest.xml. Preserve the application ID, signing identity, WebView origin and storage migration path.

## Verify

Run these checks after building. Install Chromium with **npx playwright install chromium** if needed.

~~~sh
npm test
npx playwright test
node android/check.mjs
~~~

The last check reads the assets inside the APK and exercises the mobile UI in Chromium with simulated Android callbacks. It tests quote copying and printing calls, offline assets, local persistence and a backup round trip.

On a test Android device with USB debugging enabled, use **adb install -r android/build/Palmstay.apk**. Test in airplane mode, create a sample booking, force stop and reopen, then confirm it persists. Verify the file picker, backup and restore, print dialog, clipboard, keyboard, Back gesture and display insets on the intended device. Use disposable data when testing restore.
