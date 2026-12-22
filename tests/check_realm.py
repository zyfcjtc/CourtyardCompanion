"""Run the production realm flow on scripted frames. No Android runtime or input sink."""
import os
from pathlib import Path
import subprocess
import tempfile


root = Path(__file__).resolve().parents[1]
jdk = Path(os.environ.get("CC_TEST_ROOT", root)) / "tools/amazon-corretto-17.jdk/Contents/Home/bin"


def tool(name):
    return str(jdk / name) if (jdk / name).is_file() else name


# Keep production value objects and marker interpretation. Mock only frame observations.
vision = (root / "src/RealmVision.java").read_text(encoding="utf-8")


def fragment(start, stop, source=vision):
    begin = source.index(start)
    return source[begin:source.index(stop, begin)]


observations = "\n".join((
    fragment(" static final class Card {", " private static final class Template"),
    fragment(" private static final int UNKNOWN=", "\n"),
    fragment(" int friendTab(){", " Point friendTabTarget("),
    fragment(" private static final String[] FILTERS=", " Point filter()"),
))
fixture = (root / "tests/RealmFlowRegression.java").read_text(encoding="utf-8")
# Keep the live scan and identity cache. Only glyphs, OCR and the Android UI are scripted.
names = (root / "src/LiveNames.java").read_text(encoding="utf-8")
fixture = fixture.replace("/* Production name scan */", "\n".join((
    fragment(" private final Main a;", " private final Runnable expireManual", names),
    fragment(" void start(int mask)", " private void refresh()", names),
    fragment(" boolean observe(", " // Normal manual launches", names),
)))
reminders = (root / "src/RealmReminders.java").read_text(encoding="utf-8")
begin = reminders.index(" static synchronized RealmDue fixedDue(")
fixture = fixture.replace("/* Production fixed proof */", reminders[begin:reminders.index("\n }", begin)+3])
sources = "Battle RunPlan RunJournal RunReport RealmOptions RealmDue RealmEngine RealmFlow".split()
with tempfile.TemporaryDirectory(prefix="realm-flow-") as directory:
    temp = Path(directory)
    (temp / "RealmFlowRegression.java").write_text(
        fixture.replace("/* Production observations */", observations), encoding="utf-8")
    (temp / "Point.java").write_text("""
package android.graphics;
public class Point {
 public int x,y;
 public Point(int x,int y){this.x=x;this.y=y;}
}
""", encoding="utf-8")
    subprocess.run([tool("javac"), "--release", "8", "-encoding", "UTF-8", "-classpath", temp,
                    "-d", temp, temp / "Point.java", temp / "RealmFlowRegression.java",
                    *(root / f"src/{name}.java" for name in sources)], check=True)
    subprocess.run([tool("java"), "-cp", temp, "dev.y700.duallab.RealmFlowRegression"], check=True)
