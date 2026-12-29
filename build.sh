#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
BT=${BT:-"$ANDROID_HOME/build-tools/35.0.0"}
PLAT=${PLAT:-"$ANDROID_HOME/platforms/android-35/android.jar"}
mkdir -p out
D=$(mktemp -d)
trap 'rm -rf "$D"' EXIT
"$BT/aapt2" compile --dir res -o "$D/res.zip"
"$BT/aapt2" link -I "$PLAT" --manifest AndroidManifest.xml -A assets -o "$D/base.apk" "$D/res.zip"
mkdir "$D/classes"
if [ -n "${ECJ:-}" ]; then
 java -jar "$ECJ" -proc:none -1.8 -encoding UTF-8 -cp "$PLAT" -d "$D/classes" src/dev/eric/bookmarks/*.java
else
 javac -source 8 -target 8 -encoding UTF-8 -classpath "$PLAT" -d "$D/classes" src/dev/eric/bookmarks/*.java
fi
"$BT/d8" --min-api 29 --lib "$PLAT" --output "$D" "$D"/classes/dev/eric/bookmarks/*.class
(cd "$D"; zip -q -0 base.apk classes.dex)
"$BT/zipalign" -f 4 "$D/base.apk" "$D/aligned.apk"
APK=out/BookmarkPocket-0.3.0.apk
"$BT/apksigner" sign --ks "${KEYSTORE:?}" --ks-pass env:KS_PASS --out "$APK" "$D/aligned.apk"
"$BT/apksigner" verify --verbose --print-certs "$APK"
