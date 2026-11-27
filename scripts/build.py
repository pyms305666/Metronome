"""Windows 构建入口：复用已有 SDK，并规避 Android 原生工具的中文路径问题。

用法：python scripts/build.py :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
不会修改其他项目；仅为本次进程创建空闲盘符，结束后释放并恢复 local.properties。
ANDROID_HOME/ANDROID_SDK_ROOT 可覆盖 SDK 自动发现路径。
"""
from pathlib import Path
import os
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
sdk_candidates = [os.environ.get("ANDROID_HOME"), os.environ.get("ANDROID_SDK_ROOT"),
                  str(Path.home() / "AppData/Local/Android/Sdk"),
                  str(root.parent / "音乐播放器/.tools/android-sdk")]
sdk = next((Path(p) for p in sdk_candidates if p and (Path(p) / "platforms").exists()), None)
if sdk is None:
    raise SystemExit("未找到 Android SDK。请设置 ANDROID_HOME 后重试。")

tasks = sys.argv[1:] or [":app:assembleDebug", ":app:testDebugUnitTest", ":app:lintDebug"]
if any(not t.replace(":", "").replace("-", "").isalnum() for t in tasks):
    raise SystemExit("仅接受 Gradle 任务名与简单选项。")
properties = root / "local.properties"
original = properties.read_bytes() if properties.exists() else None
mapped = []
try:
    free = [f"{letter}:" for letter in "RSTUVWXYZ" if not Path(f"{letter}:/").exists()]
    if len(free) < 2:
        raise SystemExit("需要两个空闲盘符用于中文路径兼容。")
    for drive, path in zip(free[:2], (root, sdk)):
        subprocess.run(["subst", drive, str(path)], check=True)
        mapped.append(drive)
    properties.write_text(f"sdk.dir={mapped[1]}/\n", encoding="utf-8")
    print(f"构建目录 {mapped[0]}，SDK {mapped[1]}；任务 {tasks}", flush=True)
    result = subprocess.run([str(root / "gradlew.bat"), "-p", mapped[0] + "/",
                             "--no-daemon", "--console=plain", *tasks], cwd=root)
    sys.exit(result.returncode)
finally:
    if original is None:
        properties.unlink(missing_ok=True)
    else:
        properties.write_bytes(original)
    for drive in reversed(mapped):
        subprocess.run(["subst", drive, "/D"], check=False)
