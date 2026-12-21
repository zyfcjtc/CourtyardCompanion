"""Export reviewed source and optional pinned runtime assets. Never copy the working tree."""
import argparse
from hashlib import sha256
from pathlib import Path
import re
import tempfile
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo
import assets
import verify_realm

ROOT = assets.ROOT
ICON = "res/drawable-nodpi/courtyard_bunny.png"
ICON_SHA256 = "b4d5c363f3b01680861229f2f912ec18f1ff035d7e3661290285daddc817a512"
WRAPPER = "gradle/wrapper/gradle-wrapper.jar"
WRAPPER_SHA256 = "2db75c40782f5e8ba1fc278a5574bab070adccb2d21ca5a6e5ed840888448046"
FILES = (
    "src/RealmOptions.java", "src/RealmDue.java", "src/RealmReminders.java",
    "src/RealmVision.java", "src/RealmEngine.java", "src/RealmFlow.java",
    "tests/RealmDueTest.java", "tests/RealmOptionsTest.java", "tests/RealmEngineTest.java",
    "tests/RealmVisionReplay.java", "tests/replay_realm.py", "tests/RealmFlowRegression.java",
    "tests/check_realm.py", "scripts/verify_realm.py",
    "CONTRIBUTING.md", "SECURITY.md", "docs/contributing-assets.md",
    ".github/workflows/pr.yml", ".github/pull_request_template.md",
    ".github/ISSUE_TEMPLATE/bug.md", ".github/ISSUE_TEMPLATE/feature.md",
    ".github/ISSUE_TEMPLATE/config.yml",
    "scripts/resource-keys.properties",
    "scripts/data_baseline.py",
    "tests/DataChannelTest.java",
    "tests/ResourceKeysTest.java",
    "tests/check_hot_updates.py",
    "tests/HotUpdatesRegression.java",
    "tests/test_data_publisher.py",
    "src/AssetSource.java", "src/AssetCheck.java", "src/DailyRules.java",
    "src/DataPack.java", "src/DataChannel.java", "src/DataStore.java",
    "src/HotUpdates.java", "tests/check_update_installer.py", "tests/UpdateInstallerRegression.java",
    "tests/AssetCheckTest.java", "tests/DailyRulesTest.java", "tests/DataStoreTest.java",
    "scripts/PackData.java", "scripts/pack_data.sh",
    "assets/daily.rules", "docs/hot-updates.md",
    "gradlew", "gradlew.bat", "settings.gradle", "build.gradle", "gradle.properties",
    "gradle/wrapper/gradle-wrapper.properties", "docs/compose-plan.md",
    "src/Courtyard.kt", "src/Home.kt", "src/PlanEditor.kt", "src/Records.kt",
    "src/PlanDraft.java", "tests/PlanDraftTest.java",
    "src/AppUpdates.java",
    "src/UpdateDownload.java",
    "src/UpdateIdentity.java",
    "src/UpdateInstaller.java",
    "src/UpdateJson.java",
    "src/UpdateProvider.java",
    "src/UpdateRelease.java",
    "tests/UpdateDownloadTest.java",
    "tests/UpdateIdentityTest.java",
    "tests/UpdateReleaseTest.java",
    "src/BridgeCommand.java", "src/PrepDialogs.java", "src/DailyLane.java", "scripts/measure_device.py",
    "tests/test_assets.py", "tests/test_measure_device.py", "tests/InputBench.java", "tests/BridgeCommandTest.java",
    "res/mipmap-anydpi/ic_launcher.xml",
    "src/RunReport.java", "src/ResultRows.java", "tests/RunReportTest.java",
    "src/BattleLimit.java", "src/RunSteps.java", "tests/EnduranceReplay.java", "tests/IdentityReplay.java",
    "tests/check_panel.py", "tests/check_time_limit.py", "tests/LimitRegression.java", "tests/RecoveryRegression.java", "tests/EntryDispatchRegression.java",
    "tests/check_direct_start.py", "tests/DirectStartRegression.java", "tests/EditorRegression.kt",
    "tests/BattleLimitTest.java", "tests/RunStepsTest.java", "tests/PlanStoreRegression.java",
    "tests/SharedPreferences.java", "tests/RunHistoryRegression.java",
    "src/PanelLease.java", "src/PanelPolicy.java", "src/PanelRun.java",
    "src/RunHistory.java", "src/RunJournal.java", "tests/PanelPolicyTest.java", "tests/RunJournalTest.java",
    "scripts/EntryCalibrate.java",
    "tests/RunPlanTest.java", "tests/check_background.py", "tests/check_daily.py",
    "tests/LoginProfileTest.java",
    "tests/EntryPatchTest.java",
    "tests/EntryAnchorsTest.java", "src/EntryWindow.java", "tests/EntryWindowTest.java",
    "src/RunPlan.java", "src/ScrollFloor.java", "tests/ScrollReplay.java", "scripts/scrolls.py", "src/Renewal.java", "tests/RenewalTest.java",
    "src/YardDaily.java", "tests/YardDailyTest.java",
    "src/YardRecovery.java", "tests/YardRecoveryTest.java",
    "src/DailyFinish.java", "tests/DailyFinishTest.java",
    "src/DailyGameStop.java", "tests/DailyGameStopTest.java",
    "tests/DailyShop.java", "tests/DailyShopReplay.java",
    "src/LiveNames.java", "src/NameReader.java", "src/NameGlyph.java", "tests/NameGlyphReplay.java", "tests/NameReaderReplay.java",
    "src/PlanStore.java",
    "src/PlanManager.java",
    "tests/LoginProfile.java",
    "src/EntryPatch.java",
    "src/EntryAnchors.java",
    "src/PreviewPanel.java", "src/PreviewSky.java", "src/PreviewGesture.java", "tests/PreviewGestureTest.java",
    "src/AutoEntry.java", "src/Hub.java", "src/HubArt.java",
    ".gitignore", ".gitattributes", "LICENSE", "NOTICE", "README.md", "BUILDING.md", "CALIBRATION.md", "AndroidManifest.xml", "build.sh",
    "docs/single-player-plan.md", "docs/guide.md",
    "docs/preview-home.svg", "docs/preview-scrolls.svg", "docs/preview-results.svg", *assets.THIRD_PARTY,
    "scripts/assets.py", "scripts/export_source.py", "scripts/prepare.py", "scripts/verify_apk.py",
    "scripts/calibrate.py", "tests/replay.py", "tests/bench_threads.py", "tests/run.sh",
    "src/Battle.java", "src/Bridge.java", "src/Dashboard.java", "src/EntryLogin.java",
    "src/Instances.java", "src/Keep.java", "src/LearnedButton.java", "src/Main.java", "src/Frames.java",
    "src/Pad.java", "src/Pairing.java", "src/RoomProof.java", "src/Preparation.java", "src/Preview.java", "src/Rosters.java",
    "src/Tasks.java", "src/TouchTargets.java", "src/Vision.java",
    "tests/BattleTest.java", "tests/InstancesTest.java", "tests/LearnedButtonTest.java",
    "tests/Replay.java", "tests/FramesRegression.java", "tests/RoomProofTest.java", "tests/RoomReplay.java", "tests/TouchTargetsTest.java",
)
PRIVATE = re.compile(
    r"/(?:Users|home)/[^/\s]+/|-----BEGIN [A-Z ]*PRIVATE KEY-----"
    r"|\b(?:github_pat_|gh[pousr]_)[A-Za-z0-9_]{20,}"
    r"|\badb\s+-s\s+[A-Za-z0-9_.-]{6,}"
)


def read_source(path):
    label = path.relative_to(ROOT).as_posix()
    if not path.is_file() or path.resolve() != path:
        raise SystemExit(f"白名单文件缺失或为符号链接 {label}")
    data = path.read_bytes()
    text = data.decode("utf-8")
    if "\x00" in text or PRIVATE.search(text):
        raise SystemExit(f"发现疑似敏感信息或二进制文件，停止导出 {label}")
    return data


def read_pinned(label, digest):
    path = ROOT / label
    if path.resolve() != path:
        raise SystemExit(f"请勿使用符号链接 {label}")
    data = assets.read_file(path.parent, path.name)
    if sha256(data).hexdigest() != digest:
        raise SystemExit(f"文件校验失败，请复核后更新校验值 {label}")
    return data


def realm_snapshot(root):
    try:
        return verify_realm.collect(root)
    except (OSError, ValueError) as exc:
        raise SystemExit(f"结界素材校验失败 {exc}") from exc


def export(with_assets=True):
    files = {name: read_source(ROOT / name) for name in FILES}
    # The only non-text source files are pinned separately from game assets.
    files[ICON] = read_pinned(ICON, ICON_SHA256)
    files[WRAPPER] = read_pinned(WRAPPER, WRAPPER_SHA256)
    name = "CourtyardCompanion-source.zip" if with_assets else "CourtyardCompanion-base-source.zip"
    if with_assets:
        # Custom paths, extra screenshots and calibration inputs are never exported.
        snapshot = assets.bundled_assets()
        files["scripts/assets.sha256"] = read_source(assets.LOCK)
        for label, data in snapshot.items():
            if label.endswith(".txt") and data != read_source(assets.ASSETS / label):
                raise SystemExit(f"导出过程中素材内容发生变化 {label}")
            files["assets/" + label] = data
        realm = realm_snapshot(ROOT)
        files["scripts/realm.sha256"] = read_source(ROOT / "scripts/realm.sha256")
        for label, data in realm.items():
            if label.endswith(".txt") and data != read_source(ROOT / label):
                raise SystemExit(f"导出过程中结界素材发生变化 {label}")
            files[label] = data
    dist = ROOT / "dist"
    if dist.is_symlink():
        raise SystemExit("请勿为 dist 使用符号链接")
    dist.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=dist) as tmp:
        output = Path(tmp) / name
        with ZipFile(output, "w") as archive:
            for label, data in sorted(files.items()):
                info = ZipInfo(label)
                info.create_system = 3
                info.external_attr = (0o100755 if label == "gradlew" else 0o100644) << 16
                archive.writestr(info, data, compress_type=ZIP_DEFLATED)
        output.replace(dist / name)
    print(f"已导出 {len(files)} 个文件到 dist/{name}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--with-assets", action="store_true", help="导出含内置识图素材的完整版（默认）")
    mode.add_argument("--without-assets", action="store_true", help="导出不含识图素材的基础版")
    export(not parser.parse_args().without_assets)
