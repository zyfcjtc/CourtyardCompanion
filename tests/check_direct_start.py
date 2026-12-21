"""Compile production editor, start gate and login continuation against JVM fakes."""
from pathlib import Path
import subprocess
import tempfile


ROOT = Path(__file__).resolve().parents[1]
JDK = ROOT / "tools/amazon-corretto-17.jdk/Contents/Home/bin"


def tool(name):
    return str(JDK / name) if (JDK / name).is_file() else name


def method(source, signature):
    # Simple PlanManager helpers are either one line or end at class indentation.
    begin = source.index("\n " + signature) + 1
    end = source.index("\n", begin)
    if not source[begin:end].rstrip().endswith("}"):
        end = source.index("\n }", end) + 3
    return source[begin:end]


def editor_test(out):
    # Use the Kotlin CLI in the existing Gradle wrapper, or a local kotlinc.
    import os
    import shutil
    cache = Path(os.environ.get("GRADLE_USER_HOME", Path.home() / ".gradle"))
    dist = (ROOT / "gradle/wrapper/gradle-wrapper.properties").read_text().split("distributionUrl=")[1].splitlines()[0]
    lib = next((cache / "wrapper/dists" / Path(dist).stem).glob("*/gradle-*/lib"), None)
    src = (ROOT / "src/PlanEditor.kt").read_text(encoding="utf-8")
    hub = (ROOT / "src/Hub.java").read_text(encoding="utf-8")
    fixture = (ROOT / "tests/EditorRegression.kt").read_text(encoding="utf-8")
    for name in ("submit", "launch"):
        begin = src.index("    fun " + name + "(")
        body = src[begin:src.index("\n    }", begin) + 6]
        fixture = fixture.replace("/* Production " + name + " */", body)
    begin = src.index("private class Form(")
    fixture = fixture.replace("/* Production form */", src[begin:src.index("\n}", begin) + 2])
    begin = src.index("private val cardKinds =")
    fixture = fixture.replace("/* Production realm editor */", src[begin:src.index("\n@Composable", begin)])
    for label in ("单刷账号", "模式", "庭院一键完成"):
        begin = src.index("form.update {", src.rindex('("' + label + '"'))
        fixture = fixture.replace("/* " + label + " */", src[begin:src.index("}", begin) + 1])
    home = (ROOT / "src/Home.kt").read_text(encoding="utf-8")
    for item, start in (("label", "val loginOnly ="), ("action", "val action = when {")):
        begin = home.index(start, home.index("fun HomeActions("))
        fixture = fixture.replace("/* Production " + item + " */", home[begin:home.index("}", begin) + 1])
    begin = home.index("val detail = when {", home.index("fun HomeScreen("))
    fixture = fixture.replace("/* Production detail */", home[begin:home.index("}", begin) + 1])
    kotlin = out / "EditorRegression.kt"
    kotlin.write_text(fixture, encoding="utf-8")
    hub_source = out / "Hub.java"
    methods = ("static final class Label ",
               "enum Controls ", "String state(", "String dailyName(", "String taskName(",
               "void openInitial(", "void openGuide(", "void finishGuide(",
               "boolean guideConnected(", "String guideGame(")
    constants = [line for line in hub.splitlines()
                 if line.startswith((" static final int HOME=", " static final String ENTRY="))]
    members = "\n".join(constants + [method(hub, signature) for signature in methods])
    hub_source.write_text("""
package dev.y700.duallab;
class Hub {
 final Main a;
 final PlanManager ui;
 final PlanManager.EditorSession editor;
 final Hub surface=this;
 static final class GuidePrefs {
  final java.util.Map<String,Boolean> values=new java.util.HashMap<>();
  boolean contains(String key){return values.containsKey(key);}
  java.util.Map<String,Boolean> getAll(){return values;}
  GuidePrefs edit(){return this;}
  GuidePrefs putBoolean(String key,boolean value){values.put(key,value);return this;}
  void apply(){}
 }
 final GuidePrefs prefs=new GuidePrefs(),plans=new GuidePrefs();
 int tab=EDITOR,guideReturn=HOME;
 Label current;
 String selected=ENTRY;
 Hub(Main a,PlanManager.EditorSession editor){this.a=a;this.ui=a.plans;this.editor=editor;}
 void show(int page){tab=page;}
 void cancelEditor(){tab=TASK;}
 void resetOptions(){}
""" + members + "\n" + hub[hub.index(" long lastStart;"):hub.index(" String version()")] + "}\n", encoding="utf-8")
    subprocess.run([tool("javac"), "--release", "8", "-encoding", "UTF-8", "-cp", out, "-d", out, hub_source], check=True)
    jar = out / "editor.jar"
    if lib:
        compiler = [tool("java"), "-cp", lib / "*", "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler"]
        stdlib = next(lib.glob("kotlin-stdlib-*.jar"))
        cp = os.pathsep.join(map(str, (out, stdlib)))
        compiler += ["-no-stdlib", "-no-reflect", "-classpath", cp]
    elif shutil.which("kotlinc"):
        compiler = ["kotlinc", "-classpath", out, "-include-runtime"]
        cp = str(out)
    else:
        raise SystemExit("T13 需要项目的 Gradle 发行包或本地 kotlinc，请先运行 bash gradlew --version")
    subprocess.run([*compiler, "-d", jar, kotlin], check=True)
    subprocess.run([tool("java"), "-cp", cp + os.pathsep + str(jar),
                    "dev.y700.duallab.EditorRegressionKt"], check=True)


def main():
    source = (ROOT / "src/PlanManager.java").read_text(encoding="utf-8")
    begin = source.index("\n boolean start(RunPlan ")
    consume = source.index("synchronized boolean consume(Tasks ", begin)
    gate = source[begin:source.index("\n }", consume) + 3]
    helpers = ("boolean blocked(", "String scope(", "String dailyScope(", "int taskMask(",
               "boolean hasOwner(", "boolean hasPair(", "boolean available(Battle ", "boolean available(RunPlan ",
               "String invalid(", "private RunPlan find(",
               "private boolean unchanged(RunPlan plan)", "int open(", "boolean current(",
               "final class EditorSession ")
    methods = [method(source, sig) for sig in helpers if "\n " + sig not in gate]
    fixture = (ROOT / "tests/DirectStartRegression.java").read_text(encoding="utf-8")
    fixture = fixture.replace("/* Production start */", "\n".join(methods + [gate]))
    activity = (ROOT / "src/Main.java").read_text(encoding="utf-8")
    fixture = fixture.replace("/* Production automation gate */", "\n".join(
        method(activity, sig) for sig in ("boolean interactiveUnlocked(", "boolean canAutomate(")))
    bridge = (ROOT / "src/Bridge.java").read_text(encoding="utf-8")
    launch = [line for line in bridge.splitlines()
              if line.startswith((" static final String LAUNCHED=", " private static final int NORMAL="))]
    launch += [method(bridge, sig) for sig in ("static int launchMode(", "private boolean stopped(",
                                               "String absent(", "String launch(")]
    fixture = fixture.replace("/* Production game probe */", "\n".join(launch))
    clicks = activity[activity.index(" private final java.util.ArrayDeque<Intent> reminderIntents="):
                      activity.index(" void navigateBack(")]
    lifecycle = "\n".join(method(activity, sig) for sig in ("@Override protected void onResume(",
                                                          "@Override protected void onNewIntent("))
    fixture = fixture.replace("/* Production renewal start */", lifecycle.replace("@Override ", "")
                              .replace("super.onNewIntent(intent);", "").replace("super.onResume();", "") + clicks)
    fixture = fixture.replace("/* Production probe opcode */",
                              next(line for line in bridge.splitlines() if "static final int GAME_ABSENT=" in line))
    reminders = (ROOT / "src/RealmReminders.java").read_text(encoding="utf-8")
    alerts = [line for line in reminders.splitlines()
              if line.startswith((" private static final String CHANNEL=", " private static final String DUE=", " static final String CHECK=",
                                  " private static final String FAILURE=",
                                  " private static final int FAILURE_ID="))]
    alerts += [method(reminders, sig) for sig in ("static boolean enabled(", "private static boolean enabled(",
                                                 "static boolean failureEnabled(", "static boolean prepareFailureChannel(",
                                                 "static boolean failure(")]
    fixture = fixture.replace("/* Production realm alerts */",
                              "\n".join(alerts).replace("android.R.drawable.stat_notify_error", "1"))
    fixture = fixture.replace("/* Production reminder click */", "\n".join(
        method(reminders, sig) for sig in ("private static RealmDue read(", "private static boolean current(",
                                          "static synchronized boolean schedule(",
                                          "private static PendingIntent pending(", "@Override public void onReceive(",
                                          "private static boolean post(", "static synchronized boolean pendingRetry(",
                                          "static synchronized boolean launch(",
                                          "static synchronized RealmDue consume(")).replace("@Override ", "")
                              .replace("android.R.drawable.ic_popup_reminder", "2"))
    # Reuse the in-memory SharedPreferences from the isolated PlanStore suite.
    storage = (ROOT / "tests/PlanStoreRegression.java").read_text(encoding="utf-8")
    prefs = storage[storage.index("final class Main implements"):storage.index("final class PlanStoreRegression")]
    fixture = fixture.replace("/* In-memory preferences */", prefs.replace("class Main ", "class Prefs ", 1))
    confirm = activity[activity.index(" private AlertDialog endDialog;"):activity.index(" void stopBoth()")]
    fixture = fixture.replace("/* Production end request */", confirm)
    keep = (ROOT / "src/Keep.java").read_text(encoding="utf-8")
    fixture = fixture.replace("/* Production notification guard */",
                              method(keep, "private Main owner(") + method(keep, "static boolean requestsEnd("))
    panel = (ROOT / "src/PanelRun.java").read_text(encoding="utf-8")
    fixture = fixture.replace("/* Production panel request */", method(panel, "void request(Tasks "))
    with tempfile.TemporaryDirectory(prefix="direct-start-") as folder:
        out = Path(folder)
        java = out / "DirectStartRegression.java"
        java.write_text(fixture, encoding="utf-8")
        subprocess.run([tool("javac"), "--release", "8", "-encoding", "UTF-8",
                        "-classpath", out, "-d", out, java, ROOT / "tests/SharedPreferences.java",
                        *(ROOT / "src" / name for name in ("Battle.java", "RunPlan.java", "RunSteps.java",
                                                          "Instances.java", "PlanDraft.java", "PlanStore.java",
                                                          "RealmOptions.java", "RealmDue.java"))],
                       check=True)
        editor_test(out)
        subprocess.run([tool("java"), "-cp", out, "dev.y700.duallab.DirectStartRegression"],
                       check=True)


if __name__ == "__main__":
    main()
