#!/usr/bin/env bash
# Run python3 scripts/prepare.py before the first build. Gradle caches AndroidX separately.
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

# Present legacy local SDK downloads to Gradle in the standard SDK layout.
android_home="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -z "$android_home" && -f tools/android-35/android.jar && -x tools/android-15/apksigner ]]; then
    android_home="$PWD/tools/sdk"
    mkdir -p "$android_home/platforms" "$android_home/build-tools"
    [[ -e "$android_home/platforms/android-35" ]] || ln -s ../../android-35 "$android_home/platforms/android-35"
    [[ -e "$android_home/build-tools/35.0.1" ]] || ln -s ../../android-15 "$android_home/build-tools/35.0.1"
fi
if [[ -z "$android_home" || ! -f "$android_home/platforms/android-35/android.jar" || ! -x "$android_home/build-tools/35.0.1/apksigner" ]]; then
    echo '请指定 ANDROID_HOME 并安装 platforms;android-35 和 build-tools;35.0.1' >&2
    exit 1
fi
export ANDROID_HOME="$android_home"
bin="$ANDROID_HOME/build-tools/35.0.1"

gradle_args=(--console=plain -PuiPreview=false)
if [[ "${CC_GRADLE_OFFLINE:-}" == 1 ]]; then gradle_args+=(--offline); fi
assemble() (
    # Never pass the production credentials to Gradle, plugins or Python subprocesses.
    unset CC_KEYSTORE CC_STORE_PASSWORD CC_CERT_SHA256
    bash gradlew "${gradle_args[@]}" "$1"
)

if [[ $# -eq 1 ]]; then
    # Source archives have no Git history. Gradle still checks their file list.
    if [[ -e .git ]]; then
        changes="$(git --no-optional-locks status --porcelain --untracked-files=all -- src res AndroidManifest.xml build.gradle scripts/resource-keys.properties)"
        if [[ -n "$changes" ]]; then
            echo '发布输入有未提交改动，已停止打包。' >&2
            exit 1
        fi
    fi
    assemble assembleRelease
    stage="$(mktemp -d "$PWD/build/signing.XXXXXXXX")"
    trap 'rm -rf -- "$stage"' EXIT
    "$bin/apksigner" sign --ks "$CC_KEYSTORE" --ks-pass env:CC_STORE_PASSWORD \
        --out "$stage/release.apk" build/outputs/apk/release/CourtyardCompanion-release-unsigned.apk
    signer=$("$bin/apksigner" verify --print-certs "$stage/release.apk" | awk '/certificate SHA-256 digest:/ {print $NF}')
    [[ "$signer" == "$CC_CERT_SHA256" ]] || { echo '发布证书与预期不符' >&2; exit 1; }
    (
        unset CC_KEYSTORE CC_STORE_PASSWORD CC_CERT_SHA256
        python3 -B scripts/verify_apk.py release "$bin" "$stage/release.apk"
    )
    mkdir -p dist
    cp "$stage/release.apk" dist/CourtyardCompanion-full.apk
    echo '已生成并验证完整版 dist/CourtyardCompanion-full.apk'
    exit 0
fi

assemble assembleDebug
debug_apk=CourtyardCompanion-debug.apk
"$bin/apksigner" verify "build/outputs/apk/debug/$debug_apk"
cp "build/outputs/apk/debug/$debug_apk" "$debug_apk"
echo "已生成并验证本地调试包 $debug_apk"
