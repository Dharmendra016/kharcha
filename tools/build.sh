#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
BUILD_TOOLS="$SDK/build-tools/35.0.0"
JAVA_BIN="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk}/bin"
PLATFORM="$SDK/platforms/android-35/android.jar"
rm -rf build/classes build/dex build/res build/generated
mkdir -p build/classes build/dex build/res build/signing
sed 's/<manifest /<manifest package="com.dharay.kharcha" /' app/src/main/AndroidManifest.xml > build/AndroidManifest.xml
"$BUILD_TOOLS/aapt2" compile --dir app/src/main/res -o build/res/resources.zip
"$BUILD_TOOLS/aapt2" link -o build/base.apk -I "$PLATFORM" --manifest build/AndroidManifest.xml --java build/generated build/res/resources.zip
mapfile -t SOURCES < <(find app/src/main/java build/generated -name '*.java' -print)
"$JAVA_BIN/javac" -encoding UTF-8 -source 8 -target 8 -Xlint:deprecation -Xlint:-options -classpath "$PLATFORM" -d build/classes "${SOURCES[@]}"
"$JAVA_BIN/jar" cf build/classes.jar -C build/classes .
"$BUILD_TOOLS/d8" --lib "$PLATFORM" --min-api 26 --output build/dex build/classes.jar
cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q -u ../unsigned.apk classes*.dex)
"$BUILD_TOOLS/zipalign" -f 4 build/unsigned.apk build/aligned.apk
if [[ ! -f build/signing/personal.jks ]]; then
  "$JAVA_BIN/keytool" -genkeypair -keystore build/signing/personal.jks -storepass android -keypass android -alias kharcha -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Kharcha Personal Build' >/dev/null
fi
"$BUILD_TOOLS/apksigner" sign --ks build/signing/personal.jks --ks-pass pass:android --key-pass pass:android --out build/Kharcha.apk build/aligned.apk
"$BUILD_TOOLS/apksigner" verify build/Kharcha.apk
printf 'Built %s/build/Kharcha.apk\n' "$PWD"
