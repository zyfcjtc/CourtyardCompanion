"""Compile the real foreground start gate and login continuation against JVM fakes."""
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


def main():
    source = (ROOT / "src/PlanManager.java").read_text(encoding="utf-8")
    begin = source.index("\n boolean start(RunPlan ")
    consume = source.index("synchronized boolean consume(Tasks ", begin)
    gate = source[begin:source.index("\n }", consume) + 3]
    helpers = ("boolean blocked(", "String scope(", "String dailyScope(", "int taskMask(",
               "boolean hasOwner(", "boolean hasPair(", "boolean available(Battle ", "boolean available(RunPlan ",
               "String invalid(", "private RunPlan find(",
               "private boolean unchanged(RunPlan plan)", "int open(")
    methods = [method(source, sig) for sig in helpers if "\n " + sig not in gate]
    fixture = (ROOT / "tests/DirectStartRegression.java").read_text(encoding="utf-8")
    fixture = fixture.replace("/* Production start */", "\n".join(methods + [gate]))
    # Exercise the actual editor defaults and confirmation callbacks, without Android UI.
    same = source[source.index("   boolean matchingLevel="):source.index("   teams.removeAllViews();")]
    choices = source[source.index("    boolean numbered=same"):source.index("    Spinner selector=presets")]
    fixture = fixture.replace("/* Production editor defaults */", same + choices)
    activity = (ROOT / "src/Main.java").read_text(encoding="utf-8")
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
                        "-classpath", out, "-d", out, java,
                        *(ROOT / "src" / name for name in ("Battle.java", "RunPlan.java", "RunSteps.java", "Instances.java"))],
                       check=True)
        subprocess.run([tool("java"), "-cp", out, "dev.y700.duallab.DirectStartRegression"],
                       check=True)


if __name__ == "__main__":
    main()
