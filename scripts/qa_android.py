"""在明确指定的 Android 模拟器上执行界面冒烟检查并保存证据。

所有点击坐标均来自当步 UI XML 节点的 bounds；截图只用于人工检查视觉。
用法：python scripts/qa_android.py --serial emulator-5580 [--install] [--smoke]
"""
from pathlib import Path
import argparse
import json
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "com.practice.metronome"
parser = argparse.ArgumentParser()
parser.add_argument("--serial", required=True)
parser.add_argument("--install", action="store_true")
parser.add_argument("--smoke", action="store_true")
parser.add_argument("--reset", action="store_true", help="仅清空指定模拟器内本应用的测试数据")
parser.add_argument("--output", default="artifacts/qa", help="证据目录，必须位于项目 artifacts 内")
args = parser.parse_args()
sdk = Path(os.environ.get("ANDROID_HOME", ROOT.parent / "音乐播放器/.tools/android-sdk"))
ADB = sdk / "platform-tools/adb.exe"
OUTPUT = (ROOT / args.output).resolve()
OUTPUT.relative_to((ROOT / "artifacts").resolve())
OUTPUT.mkdir(parents=True, exist_ok=True)
results = []

def adb(*command, raw=False, timeout=35):
    value = subprocess.run([str(ADB), "-s", args.serial, *command], capture_output=True, timeout=timeout)
    if value.returncode:
        raise RuntimeError(value.stderr.decode("utf-8", "replace"))
    return value.stdout if raw else value.stdout.decode("utf-8", "replace")

def dump(name):
    adb("shell", "rm", "-f", "/sdcard/metronome-qa.xml")
    result = adb("shell", "uiautomator", "dump", "/sdcard/metronome-qa.xml")
    if "ERROR" in result:
        raise RuntimeError("UI 未达到稳定状态：" + result)
    xml = adb("exec-out", "cat", "/sdcard/metronome-qa.xml", raw=True)
    (OUTPUT / f"{name}.xml").write_bytes(xml)
    return ET.fromstring(xml)

def match(tree, value, by="text"):
    # Android 字符串资源可能折叠连续空格；仅文字匹配归一化空白，ID 与描述保持精确。
    expected = " ".join(value.split()) if by == "text" else value
    nodes = [node for node in tree.iter("node")
             if (" ".join(node.get(by, "").split()) if by == "text" else node.get(by)) == expected
             and node.get("bounds") != "[0,0][0,0]"]
    if not nodes:
        raise AssertionError(f"没有找到 {by}={value}")
    return nodes[0]

def center(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    return (x1 + x2) // 2, (y1 + y2) // 2

def tap(value, by="text", name="step"):
    for attempt in range(6):
        tree = dump(name + (f"-scroll{attempt}" if attempt else ""))
        try:
            x, y = center(match(tree, value, by))
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(.3)
            return
        except AssertionError:
            scrolls = [n for n in tree.iter("node") if n.get("scrollable") == "true"]
            if not scrolls:
                raise
            horizontal = [n for n in scrolls if "Horizontal" in n.get("class", "")]
            node = horizontal[0] if horizontal and re.fullmatch(r"\d+/\d+", value) else scrolls[0]
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
            if "Horizontal" in node.get("class", ""):
                coords = (x1 + (x2-x1)*3//4, (y1+y2)//2, x1 + (x2-x1)//4, (y1+y2)//2)
            else:
                coords = ((x1+x2)//2, y1 + (y2-y1)*3//4, (x1+x2)//2, y1 + (y2-y1)//4)
            adb("shell", "input", "swipe", *map(str, coords), "350")
    raise AssertionError(f"滚动后仍找不到 {value}")

def screenshot(name):
    (OUTPUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True))

def replace(value, by, text, name):
    # 先收起上一输入框的键盘，重新测量目标 bounds，避免旧键盘把下一字段挤出可点击区域。
    method = adb("shell", "dumpsys", "input_method")
    if re.search(r"\bmInputShown=true\b", method):
        adb("shell", "input", "keyevent", "4")
        time.sleep(.2)
    tree = dump(name)
    node = match(tree, value, by)
    x, y = center(node)
    adb("shell", "input", "tap", str(x), str(y))
    adb("shell", "input", "keyevent", "123")
    for _ in range(len(node.get("text", "")) + 1):
        adb("shell", "input", "keyevent", "67")
    adb("shell", "input", "text", text)

def check(name, condition):
    if not condition:
        raise AssertionError(name)
    results.append(name)
    print("PASS", name, flush=True)


def run():
    if args.install:
        print(adb("install", "-r", str(ROOT / "app/build/outputs/apk/debug/app-debug.apk"), timeout=60), flush=True)
    if args.reset:
        adb("shell", "am", "force-stop", PACKAGE)
        adb("shell", "pm", "clear", PACKAGE)
    if args.install or args.reset:
        adb("shell", "pm", "grant", PACKAGE, "android.permission.POST_NOTIFICATIONS")
    adb("shell", "am", "start", "-n", PACKAGE + "/.ui.MainActivity")
    time.sleep(1)
    initial = dump("01-main")
    screenshot("01-main")
    check("主界面可启动", match(initial, PACKAGE + ":id/playButton", "resource-id") is not None)

    if args.smoke:
        # 单拍强弱与独立静音通过可访问名称检查，不依赖颜色推断。
        tap("第1拍，强，点击切换强弱，长按静音", "content-desc", "02-before-accent")
        check("点击强拍切换为中拍", match(dump("02-accent"), "第1拍，中，点击切换强弱，长按静音", "content-desc") is not None)
        # 高速细分、直接输入及播放停止。
        tap("输入 BPM", "content-desc", "03-tempo-open")
        replace("输入 BPM 数值", "content-desc", "320", "03-tempo-input")
        tap("应用", name="03-tempo-apply")
        tap("♩  四分音符", name="04-division-open")
        tap("三十二分音符 · 一拍 8 响", name="04-division-choice")
        tap("开始播放", "content-desc", "05-start")
        time.sleep(3)
        playing = dump("05-playing"); screenshot("05-playing")
        check("320 BPM 八等分可启动", match(playing, "停止播放", "content-desc") is not None)
        adb("shell", "input", "keyevent", "3")
        time.sleep(2)
        services = adb("shell", "dumpsys", "activity", "services", PACKAGE)
        check("切后台后仍为前台播放服务", "isForeground=true" in services)
        (OUTPUT / "05-background-service.txt").write_text(services, encoding="utf-8")
        adb("shell", "am", "start", "-n", PACKAGE + "/.ui.MainActivity")
        tap("停止播放", "content-desc", "06-stop")
        check("停止后播放按钮恢复", match(dump("06-stopped"), "开始播放", "content-desc") is not None)
        # 6/8 大拍、分母慢练与等价 BPM 换算。
        tap("4/4 拍", name="07-meter-open")
        tap("6/8", name="07-meter-preset")
        tap("应用拍号", name="07-meter-apply")
        tree = dump("07-six-eight"); screenshot("07-six-eight")
        check("6/8 默认大拍与自然三等分", match(tree, "6/8 拍 · 大拍") is not None)
        tap("输入 BPM", "content-desc", "07-convert-tempo")
        replace("输入 BPM 数值", "content-desc", "60", "07-convert-value")
        tap("应用", name="07-convert-set")
        tap("6/8 拍 · 大拍", name="07-convert-meter")
        tap("按附点四分音符大拍计数（6/8、9/8 等）", name="07-convert-mode")
        tap("应用拍号", name="07-convert-apply")
        check("6/8 大拍 60 等价转换为慢练 180", match(dump("07-converted"), "八分音符 = 180") is not None)
        tap("输入 BPM", "content-desc", "07-fast-tempo")
        replace("输入 BPM 数值", "content-desc", "320", "07-fast-value")
        tap("应用", name="07-fast-set")
        # 在高速报数下必须给出选择，不能悄悄降速或截断。
        tap("音色 · 电子滴答  ›", name="08-sound-open")
        tap("中文报数", name="08-voice-choice")
        tap("使用所选音色", name="08-voice-apply")
        check("高速人声出现保护选择", match(dump("08-voice-guard"), "当前速度无法完整报数") is not None)
        tap("取消", name="08-voice-cancel")
        tap("练习预设", name="09-presets")
        replace("预设名称", "content-desc", "smoke-practice", "09-preset-name")
        # 收起键盘，面板按保存按钮的实时 bounds 点击。
        adb("shell", "input", "keyevent", "4")
        tap("保存当前练习", name="09-preset-save")
        check("练习预设写入 Room 并刷新", match(dump("09-presets-saved"), "smoke-practice  ›") is not None)
        screenshot("09-presets-saved")
        adb("shell", "input", "keyevent", "4")
        adb("shell", "am", "force-stop", PACKAGE)
        adb("shell", "am", "start", "-n", PACKAGE + "/.ui.MainActivity")
        restored = dump("10-restored")
        check("进程重启后恢复拍号和速度", match(restored, "八分音符 = 320") is not None)

    (OUTPUT / "results.json").write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding="utf-8")
    (OUTPUT / "crash.log").write_text(adb("logcat", "-b", "crash", "-d"), encoding="utf-8")
    print(json.dumps(results, ensure_ascii=False), flush=True)


if __name__ == "__main__":
    run()
