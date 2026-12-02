#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
BT="$SDK/build-tools/35.0.0"
JDK="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk}/bin"
PLATFORM="$SDK/platforms/android-35/android.jar"
mkdir -p build/device-tests/classes build/device-tests/dex
"$BT/aapt2" link -o build/device-tests/base.apk -I "$PLATFORM" --manifest tests/android/AndroidManifest.xml
"$JDK/javac" -source 8 -target 8 -cp "$PLATFORM:build/classes" -d build/device-tests/classes tests/android/DbInstrumentation.java
"$JDK/jar" cf build/device-tests/classes.jar -C build/device-tests/classes .
"$BT/d8" --lib "$PLATFORM" --classpath build/classes.jar --min-api 26 --output build/device-tests/dex build/device-tests/classes.jar
cp build/device-tests/base.apk build/device-tests/unsigned.apk
(cd build/device-tests/dex && zip -q -u ../unsigned.apk classes*.dex)
"$BT/zipalign" -f 4 build/device-tests/unsigned.apk build/device-tests/aligned.apk
"$BT/apksigner" sign --ks build/signing/personal.jks --ks-pass pass:android --key-pass pass:android --out build/Kharcha-tests.apk build/device-tests/aligned.apk
printf 'Built device tests. Run: adb install -r build/Kharcha-tests.apk && adb shell am instrument -w com.dharay.kharcha.tests/com.dharay.kharcha.DbInstrumentation\n'
