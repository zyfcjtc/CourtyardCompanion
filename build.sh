#!/usr/bin/env bash
# Offline build. Run python3 scripts/prepare.py once before the first build.
set -euo pipefail
cd "$(dirname "$0")"
if [[ $# -gt 1 || ( $# -eq 1 && "${1:-}" != --release ) ]]; then
    echo "Usage: bash build.sh [--release]" >&2
    exit 2
fi
if [[ $# -eq 1 ]]; then
    : "${CC_KEYSTORE:?缺少发布签名文件路径}" "${CC_STORE_PASSWORD:?缺少签名口令}" "${CC_CERT_SHA256:?缺少预期证书指纹}"
    if [[ ! -f "$CC_KEYSTORE" || ! "$CC_CERT_SHA256" =~ ^[a-f0-9]{64}$ || -n "${CC_ASSETS:-}" || -n "${DUAL_ASSETS:-}" || ! -f scripts/assets.sha256 ]]; then
        echo '发布时必须提供已有密钥、证书指纹及内置素材清单，不能指定个人素材目录。' >&2
        exit 1
    fi
fi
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

if [[ $# -eq 1 ]]; then
    "$bin/apksigner" sign --ks "$CC_KEYSTORE" --ks-pass env:CC_STORE_PASSWORD \
        --out "$stage/release.apk" "$stage/aligned.apk"
    signer=$("$bin/apksigner" verify --print-certs "$stage/release.apk" | awk '/certificate SHA-256 digest:/ {print $NF}')
    [[ "$signer" == "$CC_CERT_SHA256" ]] || { echo '发布证书与预期不符' >&2; exit 1; }
    mkdir -p dist
    cp "$stage/release.apk" dist/CourtyardCompanion-full.apk
    echo '已生成并验证完整版 dist/CourtyardCompanion-full.apk'
    exit 0
fi

if [[ ! -f tools/debug.jks ]]; then
    (umask 077; keytool -genkeypair -keystore tools/debug.jks -storepass android -keypass android \
        -alias test -keyalg RSA -validity 3650 -dname 'CN=Courtyard Companion Debug')
fi
debug_apk=CourtyardCompanion-debug.apk
"$bin/apksigner" sign --ks tools/debug.jks --ks-pass pass:android --out "$debug_apk" "$stage/aligned.apk"
"$bin/apksigner" verify "$debug_apk"
echo "已生成并验证本地调试包 $debug_apk"
