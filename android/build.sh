#!/bin/sh
# Builds build/qamoosi.apk from ../web (the website) + this folder (the Android shell).
# Needs: aapt javac dalvik-exchange zipalign apksigner keytool + android.jar (see the workflow file).
# Optional environment variables: VERSION_CODE (must go up with every release), KS_PASS.
set -e
cd "$(dirname "$0")"
ANDROID_JAR=${ANDROID_JAR:-/usr/lib/android-sdk/platforms/android-23/android.jar}
VC=${VERSION_CODE:-1}
KS_PASS=${KS_PASS:-qamoosi123}
rm -rf build && mkdir -p build/gen build/obj build/web
cp ../web/* build/web/
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I "$ANDROID_JAR"
javac -nowarn -encoding utf-8 -source 8 -target 8 -bootclasspath "$ANDROID_JAR" -d build/obj $(find src build/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/obj
aapt package -f -M AndroidManifest.xml -S res -A build/web -I "$ANDROID_JAR" \
  --replace-version --version-code "$VC" --version-name "1.$VC" -0 arsc -F build/unaligned.apk
(cd build && aapt add unaligned.apk classes.dex >/dev/null)
zipalign -f -p 4 build/unaligned.apk build/aligned.apk
if [ ! -f qamoosi.keystore ]; then
  echo "WARNING: no qamoosi.keystore found, creating a NEW key. An app signed with a different key cannot update the installed one."
  keytool -genkeypair -keystore qamoosi.keystore -storepass "$KS_PASS" -keypass "$KS_PASS" -alias qamoosi -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Qamoosi"
fi
apksigner sign --ks qamoosi.keystore --ks-pass pass:"$KS_PASS" --key-pass pass:"$KS_PASS" --min-sdk-version 26 --out build/qamoosi.apk build/aligned.apk
echo "OK: android/build/qamoosi.apk (version code $VC)"
