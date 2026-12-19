#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
if [ -d tools/amazon-corretto-17.jdk/Contents/Home/bin ]; then
  export PATH="$PWD/tools/amazon-corretto-17.jdk/Contents/Home/bin:$PATH"
fi
mkdir -p out/tests
javac --release 8 -encoding UTF-8 -d out/tests src/{BridgeCommand,Battle,BattleLimit,RunSteps,Renewal,YardDaily,YardRecovery,DailyFinish,DailyGameStop,EntryPatch,EntryAnchors,EntryWindow,RunPlan,PlanDraft,RunReport,ResultRows,RoomProof,Instances,LearnedButton,TouchTargets,PreviewGesture,PanelPolicy,RunJournal,UpdateDownload,UpdateRelease,UpdateIdentity}.java tests/LoginProfile.java tests/*Test.java
for suite in BridgeCommand Battle BattleLimit RunSteps Renewal YardDaily YardRecovery DailyFinish DailyGameStop EntryPatch EntryAnchors EntryWindow LoginProfile RunPlan PlanDraft RunReport RoomProof Instances LearnedButton TouchTargets PreviewGesture PanelPolicy RunJournal UpdateDownload UpdateRelease UpdateIdentity; do
  java -cp out/tests dev.y700.duallab.${suite}Test
done
# Isolate minimal display/consumer stubs from the app and other suites.
mkdir -p out/frames-tests
javac --release 8 -encoding UTF-8 -d out/frames-tests src/Frames.java tests/FramesRegression.java
java -XX:MaxDirectMemorySize=32m -cp out/frames-tests dev.y700.duallab.FramesRegression
# Exercise the production journal writer with a deterministic storage failure.
mkdir -p out/history-tests
javac --release 8 -encoding UTF-8 -d out/history-tests src/{Battle,RunReport,RunJournal,RunHistory}.java tests/SharedPreferences.java tests/RunHistoryRegression.java
java -cp out/history-tests dev.y700.duallab.RunHistoryRegression
mkdir -p out/plans-tests
javac --release 8 -encoding UTF-8 -d out/plans-tests src/{Battle,RunPlan,PlanStore}.java tests/{SharedPreferences,PlanStoreRegression}.java
java -cp out/plans-tests dev.y700.duallab.PlanStoreRegression
python3 -B tests/test_assets.py
python3 -B tests/test_measure_device.py
# T1–T4, T9, T13 and the Kotlin editor callbacks (T5–T8 run in PlanDraftTest).
python3 tests/check_direct_start.py
python3 tests/check_time_limit.py
