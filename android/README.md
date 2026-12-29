# Native Android app

The Android package contains Java, two static Manrope weights instantiated from the variable font, the room photos, launcher icon and third-party notices. It has no WebView, JavaScript bundle, server or network dependency. The browser edition at the project root is built independently.

- **MainActivity.java** handles the booking workflow, rate editing and Android document picker.
- **Screen.java** builds native layouts and dialogs. **Receipt.java** creates a PDF for the Android print service.
- **Hotel.java** defines availability and pricing. Amounts use whole rupees or integer US cents. **Json.java** validates imports, including version 1 exports and historical quote arithmetic.
- **Storage.java** syncs a temporary file before atomically replacing `files/palmstay.json`. It then updates two SQLite recovery snapshots in one transaction. Database rows are chunked to avoid cursor limits. If mirroring fails, the JSON remains the primary copy and the app reports a warning. All disk operations run on a serial executor.

## Build

Use Linux with JDK 21, zip, unzip, Android SDK Platform 36 and Build Tools 35.0.0. Run from the repository root with a private keystore containing alias **palmstay**. Use the same password for the keystore and key.

~~~sh
export ANDROID_HOME="$HOME/Android/Sdk"
export PALMSTAY_KEYSTORE="$HOME/.palmstay-signing/palmstay.p12"
export PALMSTAY_PASS_FILE="$HOME/.palmstay-signing/pass"
./android/build.sh
~~~

The build script links the Android resources and media, compiles the native app, aligns and signs the APK and checks the signature. Output is **android/build/Palmstay.apk**.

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

For updates, increment **versionCode** and update **versionName** in AndroidManifest.xml. Keep the same signing key and package ID. Version 1 users must export a JSON backup before updating. See the [upgrade instructions](../README.md).

## Verify

After building, run **python3 android/test.py** with Python 3.11 or later and curl. The first run downloads pinned Robolectric, Android runtime and test libraries into the ignored build folder. The runner checks SHA-256 digests and runs JUnit with local dependencies. The test runtime loads resources from the APK and runs the Java source compiled for the test JVM. It saves screen captures under **android/build/**.

Test on a separate Android device using **adb install -r android/build/Palmstay.apk**. At minimum, check the version 1 export and import, offline startup, two currencies, restart persistence, native print and file pickers, keyboard, Back and rotation. Use disposable test bookings for recovery checks.
