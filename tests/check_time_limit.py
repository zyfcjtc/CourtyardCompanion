"""Run the production Tasks loop and both ends of its timed-tap protocol on the JVM."""
from pathlib import Path
import re
import subprocess
import tempfile


ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "out/v011/flow"
JDK = ROOT / "tools/amazon-corretto-17.jdk/Contents/Home/bin"


def read(name):
    return (ROOT / name).read_text(encoding="utf-8")


def tool(name):
    return str(JDK / name) if (JDK / name).is_file() else name


def main():
    # Keep saved-plan launch, begin, frame dispatch, and all Lane code verbatim.
    tasks = re.sub(r"^import android\..*?;\n", "", read("src/Tasks.java"), flags=re.M)
    daily = re.sub(r"^import android\..*?;\n", "", read("src/DailyLane.java"), flags=re.M)
    main = read("src/Main.java")
    dispatch = main[main.index(" String call(int op,"):main.index(" class Slot implements ")]
    entry = read("src/AutoEntry.java")
    # Exercise both the frame gate and the last check after power/keyguard calls.
    visibility = entry[entry.index(" void onHidden("):entry.index(" boolean alive(")]
    identity = entry[entry.index("  Side(int i,boolean renewal)"):entry.index("  synchronized boolean current(")]
    picker = entry[entry.index("  boolean interruptedPicker("):entry.index("  void retryPicker(")]
    fresh = entry[entry.index(" boolean fresh("):entry.index(" void frame(")]
    # Run Side's actual observation gate and game login branches against label-only frames.
    seen = entry[entry.index("  long retryAt,"):entry.index("  boolean readyToSend(")]
    selection = entry[entry.index("   if(anchors.region(buffer))"):entry.index("   if(!checkYard(")]
    notices = entry[entry.index("   vision.load(buffer);")+len("   vision.load(buffer);"):entry.index("   if(!recovery.waiting()&&!page.equals")]
    entry = entry[entry.index("  boolean readyToSend("):entry.index("  void handle(")]
    entry = entry.replace("android.util.Log.", "Log.")
    queue = main[main.index(" boolean launching(int serial)"):main.index(" void finishLaunch(")]
    login = read("tests/EntryDispatchRegression.java")
    login = login.replace("/* Entry visibility */", visibility).replace("/* Entry identity */", identity)
    login = login.replace("/* Interrupted picker */", picker)
    login = login.replace("/* Entry notices */", notices)
    login = login.replace("/* Entry seen */", seen).replace("/* Entry selection */", selection)
    login = login.replace("/* Entry frame */", fresh).replace("/* Entry dispatch */", entry)
    login = login.replace("/* Launch queue */", queue)
    learned = read("src/EntryLogin.java")
    learned = learned[learned.index(" void frame("):learned.index(" void show(")]
    login = login.replace("/* Learned frame */", learned.replace("android.util.Log.", "Log."))
    bridge = read("src/Bridge.java")
    tap = bridge.split("else if(op==3||op==5){", 1)[1].split("}else release(i);", 1)[0]
    # The only input sink in the harness is an in-memory counter.
    fixture = read("tests/LimitRegression.java")
    fixture = fixture.replace("/* Main dispatch */", dispatch).replace("/* Bridge tap */", tap)
    # Use the real initial-invitation and renewal paths. Only substitute the
    # bitmap/OCR observations, as in the other label-only frame fixtures.
    pair = read("src/Pairing.java")
    pair_steps = pair[pair.index(" void next(Step"):pair.index(" boolean press(")]
    incoming = pair[pair.index(" void process("):pair.index('  if(!v.has("INVITE_ENSURE")')] + " }\n"
    acceptance = pair[pair.index(" boolean accept("):pair.index(" void resetRoom(")]
    image_checks = acceptance[acceptance.index("  boolean useDefault="):acceptance.index("  Renewal.Banner banner=")]
    acceptance = acceptance.replace(image_checks, """
  checks++;
  boolean useDefault=again&&inviteChecked&&t.v.has("GEAR");
  boolean verified=t.v.has("OUR_CAPTAIN")&&t.v.has("INVITE_"+plan.level);
""")
    fixture = fixture.replace("/* Invitation flow */", pair_steps + incoming + acceptance)
    prep = read("src/Preparation.java")
    fixture = fixture.replace("/* Bonus gate */", prep[prep.index(" void checkBonus("):prep.index(" void navigate(")])
    # Compile the entire GEAR case, including the reset on a missing dialog.
    gear = (prep[prep.index(" volatile int action,side;"):prep.index(" int nextRead,")]
            + prep[prep.index(" boolean valid()"):prep.index(" String gearSummary(")]
            + prep[prep.index(" boolean press("):prep.index(" void createRoom(")]
            + prep[prep.index(" void handle("):prep.index("  if(action==PAIR)")]
            + prep[prep.index("  if(action==GEAR){"):prep.index("  if(action==NAV){navigate(")] + " }\n")
    vision = read("src/Vision.java")
    fixture = fixture.replace("/* Tap limits */", vision[vision.index(" Point tapPoint("):vision.index(" Point find(")])
    dialogs = (vision[vision.index(" boolean contractPrompt("):vision.index(" boolean dungeon(")]
               + vision[vision.index(" boolean gearDialog("):vision.index(" boolean presetClosed(")])
    fixture = fixture.replace("/* Gear handler */", gear).replace("/* Gear dialogs */", dialogs)
    deps = ("RunPlan RealmDue RealmOptions RunSteps Battle BattleLimit Renewal DailyFinish DailyRules YardDaily YardRecovery "
            "AssetSource TouchTargets PanelPolicy RunJournal RunReport RunHistory EntryWindow EntryPatch EntryAnchors").split()
    OUT.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=OUT) as folder:
        out = Path(folder)
        (out / "EntryDispatchRegression.java").write_text(login, encoding="utf-8")
        (out / "Tasks.java").write_text(tasks, encoding="utf-8")
        (out / "DailyLane.java").write_text(daily, encoding="utf-8")
        (out / "LimitRegression.java").write_text(fixture, encoding="utf-8")
        subprocess.run([tool("javac"), "--release", "8", "-encoding", "UTF-8", "-d", out,
                        "-classpath", out, out / "Tasks.java", out / "DailyLane.java", out / "LimitRegression.java",
                        ROOT / "tests/SharedPreferences.java", ROOT / "tests/RecoveryRegression.java", out / "EntryDispatchRegression.java",
                        *(ROOT / f"src/{name}.java" for name in deps)], check=True)
        for suite in ("LimitRegression", "GearRegression", "EntryDispatchRegression", "RecoveryRegression"):
            subprocess.run([tool("java"), "-cp", out, "dev.y700.duallab." + suite], cwd=ROOT, check=True)


if __name__ == "__main__":
    main()
