#!/usr/bin/env bash
# Offline, local debug build. Run python3 scripts/prepare.py once before the first build.
set -euo pipefail
cd "$(dirname "$0")"
if [[ -z "${JAVA_HOME:-}" && -d tools/amazon-corretto-17.jdk/Contents/Home ]]; then
    export JAVA_HOME="$PWD/tools/amazon-corretto-17.jdk/Contents/Home"
fi
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi

android_home="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -n "$android_home" ]]; then
    sdk="$android_home/platforms/android-35/android.jar"
    bin="$android_home/build-tools/35.0.1"
else
    sdk="$PWD/tools/android-35/android.jar"
    bin="$PWD/tools/android-15"
fi
if [[ ! -f "$sdk" || ! -x "$bin/d8" ]]; then
    echo '请指定 ANDROID_HOME 并安装 platforms;android-35 和 build-tools;35.0.1' >&2
    exit 1
fi
for tool in python3 java javac jar keytool zip; do
    command -v "$tool" >/dev/null || { echo "缺少 $tool，请查看 BUILDING.md" >&2; exit 1; }
done

# Use a new directory so old class files, private screenshots and test libraries stay out.
mkdir -p out
stage="$(mktemp -d "$PWD/out/apk.XXXXXXXX")"
trap 'rm -rf -- "$stage"' EXIT
python3 scripts/prepare.py --offline --stage "$stage"
python3 scripts/assets.py --stage "$stage/assets"
mkdir -p "$stage/assets/licenses/CourtyardCompanion"
cp LICENSE NOTICE "$stage/assets/licenses/CourtyardCompanion/"
if [[ -f "$stage/assets/templates.txt" ]]; then
    cp tools/names.onnx "$stage/assets/names.onnx"
else
    # A source-only preview has no vision resources and never invokes OCR.
    rm -f "$stage/lib/arm64-v8a/libonnxruntime.so" "$stage/lib/arm64-v8a/libonnxruntime4j_jni.so"
fi
mkdir -p "$stage/classes"
javac --release 8 -encoding UTF-8 -classpath "$sdk:$stage/jars/*" -d "$stage/classes" src/*.java
jar cf "$stage/app.jar" -C "$stage/classes" .
"$bin/d8" --min-api 32 --lib "$sdk" --output "$stage" "$stage/app.jar" "$stage"/jars/*.jar
"$bin/aapt2" compile res/drawable-nodpi/courtyard_bunny.png res/mipmap-anydpi/ic_launcher.xml -o "$stage/icons.zip"
"$bin/aapt2" link -A "$stage/assets" -I "$sdk" --manifest AndroidManifest.xml -o "$stage/raw.apk" "$stage/icons.zip"
(cd "$stage" && zip -q raw.apk classes.dex lib/arm64-v8a/*.so)
"$bin/zipalign" -P 16 -f 4 "$stage/raw.apk" "$stage/aligned.apk"

if [[ ! -f tools/debug.jks ]]; then
    (umask 077; keytool -genkeypair -keystore tools/debug.jks -storepass android -keypass android \
        -alias test -keyalg RSA -validity 3650 -dname CN=DualLab)
fi
"$bin/apksigner" sign --ks tools/debug.jks --ks-pass pass:android --out DualLab.apk "$stage/aligned.apk"
"$bin/apksigner" verify DualLab.apk
echo '已生成并验证本地调试包 DualLab.apk'
