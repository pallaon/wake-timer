#!/bin/bash
set -eu
cd "$(dirname "$0")"
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
sdk="$HOME/Library/Android/sdk"
export PATH="$JAVA_HOME/bin:$sdk/build-tools/36.0.0:$PATH"
platform="$sdk/platforms/android-36/android.jar"
build=$(mktemp -d)
trap 'rm -rf "$build"' EXIT
mkdir "$build/classes" "$build/generated" "$build/assets"
cp ../index.html "$build/assets/index.html"
aapt2 compile --dir res -o "$build/res.zip"
aapt2 link -I "$platform" -A "$build/assets" --manifest AndroidManifest.xml -o "$build/app.apk" \
  --java "$build/generated" "$build/res.zip"
javac --release 8 -encoding UTF-8 -classpath "$platform" -d "$build/classes" \
  MainActivity.java Distribution.java TimerAlerts.java WidgetState.java WakeWidget.java "$build/generated/kr/personal/waketime/R.java"
d8 --lib "$platform" --min-api 26 --output "$build" "$build"/classes/kr/personal/waketime/*.class
zip -qj "$build/app.apk" "$build/classes.dex"
zipalign -f 4 "$build/app.apk" "$build/aligned.apk"
key="${WAKE_KEYSTORE:-$HOME/.android/wake-timer.p12}"
if [ ! -f "$key" ]; then
  keytool -genkeypair -keystore "$key" -alias wake -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Personal Wake Timer"
fi
apksigner sign --ks "$key" --v4-signing-enabled false --out WakeTimer.apk "$build/aligned.apk"
apksigner verify --verbose WakeTimer.apk
