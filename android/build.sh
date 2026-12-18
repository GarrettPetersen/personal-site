#!/bin/bash
# Run from the repository root with Android SDK 35 and a private signing key.
set -euo pipefail
tools=${DESK_BUILD_TOOLS:-"$ANDROID_HOME/build-tools/35.0.0"}
platform=${DESK_PLATFORM:-"$ANDROID_HOME/platforms/android-35/android.jar"}
key="$HOME/.android/project-desk.p12"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir -p "$work"/{java,classes,dex} public/desk
"$tools/aapt2" compile --dir android/res -o "$work/res.zip"
"$tools/aapt2" link -I "$platform" --manifest android/AndroidManifest.xml \
  --java "$work/java" -o "$work/widget.apk" "$work/res.zip"
javac -J-Xmx96m --release 8 -Xlint:-options -classpath "$platform" \
  -d "$work/classes" "$work/java/com/garrettpetersen/desk/R.java" android/src/*.java
java -Xmx128m -cp "$tools/lib/d8.jar" com.android.tools.r8.D8 --thread-count 1 \
  --lib "$platform" --min-api 26 --output "$work/dex" "$work/classes/com/garrettpetersen/desk/"*.class
zip -qj "$work/widget.apk" "$work/dex/classes.dex"
"$tools/zipalign" -f 4 "$work/widget.apk" "$work/aligned.apk"
"$tools/apksigner" sign --ks "$key" --ks-pass "file:$key.pass" --v4-signing-enabled false \
  --out "$work/signed.apk" "$work/aligned.apk"
"$tools/apksigner" verify --verbose "$work/signed.apk"
cp "$work/signed.apk" public/desk/project-desk.apk
