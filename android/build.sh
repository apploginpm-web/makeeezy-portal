#!/bin/sh
# Use: KEYSTORE=/path/makeeezy.keystore KSPASS=xxxx ./build.sh   (Debian/Ubuntu: aapt aapt2 dalvik-exchange zipalign apksigner android-sdk-platform-23)
set -e
cd "$(dirname "$0")"
JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
OUT=$(mktemp -d)
mkdir "$OUT/gen" "$OUT/obj"
aapt2 compile --dir res -o "$OUT/res.zip"
aapt2 link -I "$JAR" --manifest AndroidManifest.xml --java "$OUT/gen" -o "$OUT/base.apk" "$OUT/res.zip"
javac -nowarn -source 8 -target 8 -bootclasspath "$JAR" -d "$OUT/obj" $(find src "$OUT/gen" -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output="$OUT/classes.dex" "$OUT/obj"
(cd "$OUT" && zip -q base.apk classes.dex)
zipalign -f 4 "$OUT/base.apk" "$OUT/aligned.apk"
apksigner sign --ks "$KEYSTORE" --ks-pass env:KSPASS --min-sdk-version 26 --out "${APK:-$OUT/MakeeezyAcademy.apk}" "$OUT/aligned.apk"
echo "${APK:-$OUT/MakeeezyAcademy.apk}"
