#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ -d tools/amazon-corretto-17.jdk/Contents/Home/bin ]]; then
    export PATH="$PWD/tools/amazon-corretto-17.jdk/Contents/Home/bin:$PATH"
fi
stage="$(mktemp -d)"
trap 'rm -rf -- "$stage"' EXIT
unset CC_KEYSTORE CC_STORE_PASSWORD CC_CERT_SHA256 CC_ASSETS DUAL_ASSETS
(
    python3 -B scripts/assets.py
    javac --release 8 -encoding UTF-8 -d "$stage" scripts/PackData.java \
        src/{AssetCheck,AssetSource,DailyFinish,DailyRules,DataPack,EntryPatch,EntryAnchors}.java
)
case "${1:-}" in
    --check) [[ $# == 1 ]] || exit 2 ;;
    --sign-test) [[ $# == 2 ]] || exit 2; set -- "$@" . ;;
    --sign)
        [[ $# == 3 ]] || exit 2
        mkdir "$stage/base"
        python3 -B scripts/data_baseline.py "$3" "$stage/base"
        set -- "$1" "$2" "$stage/base" ;;
    *) echo 'Usage: --check | --sign-test REV | --sign REV vX.Y.Z' >&2; exit 2 ;;
esac
java -cp "$stage" dev.y700.duallab.PackData "$@"
