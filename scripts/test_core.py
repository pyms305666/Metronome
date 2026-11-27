"""不用 Android 设备验证真实排拍/混音实现；依赖 Gradle 下载到用户缓存的 JUnit。"""
from pathlib import Path
import subprocess
import os

root = Path(__file__).resolve().parents[1]
cache = Path.home() / ".gradle/caches/modules-2/files-2.1"
libraries = [next((cache / group).rglob(pattern)) for group, pattern in
             [("junit/junit/4.13.2", "junit-4.13.2.jar"),
              ("org.hamcrest/hamcrest-core/1.3", "hamcrest-core-1.3.jar")]]
output = root / ".tools/core-tests"
output.mkdir(parents=True, exist_ok=True)
sources = list((root / "app/src/main/java/com/practice/metronome/domain").glob("*.java"))
for name in ["SoundBank", "PlaybackTimeline", "PcmRenderer"]:
    sources.append(root / f"app/src/main/java/com/practice/metronome/audio/{name}.java")
sources += list((root / "app/src/test/java").rglob("*.java"))
classpath = os.pathsep.join(map(str, libraries))
subprocess.run(["javac", "-encoding", "UTF-8", "-cp", classpath, "-d", str(output),
                *map(str, sources)], check=True)
subprocess.run(["java", "-cp", str(output) + os.pathsep + classpath,
                "org.junit.runner.JUnitCore", "com.practice.metronome.CoreTest"], check=True)
