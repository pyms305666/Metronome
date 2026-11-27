"""将已通过检查的 APK、源码和验证记录整理到 artifacts，不包含本机 SDK/缓存/私有配置。"""
from pathlib import Path
import hashlib
import json
import re
import shutil
import xml.etree.ElementTree as ET
import zipfile

root = Path(__file__).resolve().parents[1]
version = re.search(r"versionName '([^']+)'", (root / "app/build.gradle").read_text(encoding="utf-8")).group(1)
output = root / "artifacts"
output.mkdir(exist_ok=True)
# 交付脚本先核实结果，避免把未跑完的模拟器检查误写成已完成。
suite = ET.parse(root / "app/build/test-results/testDebugUnitTest/TEST-com.practice.metronome.CoreTest.xml").getroot()
if int(suite.get("failures", "1")) or int(suite.get("errors", "1")):
    raise SystemExit("核心测试未通过，停止打包。")
qa_folder = output / ("qa-english-" + version)
android16 = json.loads((qa_folder / "english-results.json").read_text(encoding="utf-8"))
if len(android16) < 13:
    raise SystemExit("英文音色 Android 16 增量验证未完成。")
# 独立保留旧版本验证材料，不把 1.0.0 的 24 项检查冒充本次重新执行。
apk = output / f"律动节拍器-{version}-debug.apk"
shutil.copyfile(root / "app/build/outputs/apk/debug/app-debug.apk", apk)
with zipfile.ZipFile(apk) as package:
    for folder in ["voice", "voice-en"]:
        expected = {f"assets/{folder}/n{i:02}.wav" for i in range(1, 33)}
        if not expected.issubset(set(package.namelist())):
            raise SystemExit("安装包缺少离线报数素材：" + folder)
verification = output / ("verification-" + version)
verification.mkdir(exist_ok=True)
summary = {
    "version": version + "-debug", "language": "Java", "minSdk": 26, "targetSdk": 35,
    "apk_sha256": hashlib.sha256(apk.read_bytes()).hexdigest(),
    "unit_tests": {key: suite.get(key) for key in ["tests", "failures", "errors", "time"]},
    "android16_api": 36, "android16_incremental_english_checks": android16,
    "previous_version_full_qa": "1.0.0: artifacts/qa-android16 (not rerun for 1.0.1)",
    "bundled_speech": {"Chinese": 32, "English": 32},
    "audio_validation": "production PCM renderer; 30-minute offline sequence; real-device acoustics pending",
    "physical_android16_speaker_verified": False, "physical_bluetooth_verified": False,
}
(verification / "verification-summary.json").write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")
for source, target in [
    ("app/build/reports/lint-results-debug.txt", "lint-results-debug.txt"),
    ("app/build/reports/lint-results-debug.html", "lint-results-debug.html"),
    ("app/build/test-results/testDebugUnitTest/TEST-com.practice.metronome.CoreTest.xml", "core-tests.xml"),
    (".tools/build-delivery.log", "build.log"),
]:
    shutil.copyfile(root / source, verification / target)
shutil.copyfile(qa_folder / "05-english-sound-sheet.png", output / "英文音色预览.png")

sources = [p for p in root.iterdir() if p.is_file() and
           (p.suffix in {".md", ".gradle", ".properties"} or p.name in {"gradlew", "gradlew.bat", ".gitignore"})
           and p.name != "local.properties"]
for folder in ["app/src", "gradle", "scripts"]:
    sources.extend(p for p in (root / folder).rglob("*") if p.is_file() and "__pycache__" not in p.parts)
sources.append(root / "app/build.gradle")
archive = output / f"律动节拍器-{version}-source.zip"
with zipfile.ZipFile(archive, "w", compression=zipfile.ZIP_DEFLATED) as bundle:
    for path in sorted(set(sources)):
        bundle.write(path, path.relative_to(root).as_posix())
hash_file = output / "SHA256SUMS.txt"
hashes = [line for line in hash_file.read_text(encoding="utf-8").splitlines()
          if not line.endswith(apk.name) and not line.endswith(archive.name)] if hash_file.exists() else []
for path in [apk, archive]:
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    hashes.append(f"{digest}  {path.name}")
    print(f"{path.name}: {path.stat().st_size:,} bytes; SHA-256 {digest}")
hash_file.write_text("\n".join(hashes) + "\n", encoding="utf-8")
