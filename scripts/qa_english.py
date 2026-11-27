"""在专用 Android 16 模拟器验证英文音色增量；保留旧版数据执行覆盖安装。

点击及滚动复用实时 XML bounds 工具。仅验证流程，不代表真人听感验收。
"""
from qa_android import adb, args, dump, tap, match, replace, screenshot, check, results, OUTPUT, ROOT, PACKAGE
import json
import time


def choose_sound(label, step):
    tree = dump(step + '-main')
    button = match(tree, PACKAGE + ':id/soundButton', 'resource-id')
    tap(button.get('text'), name=step + '-open')
    tap(label, name=step + '-choice')
    tap('使用所选音色', name=step + '-apply')


def tempo(value, step):
    tap('输入 BPM', 'content-desc', step + '-open')
    replace('输入 BPM 数值', 'content-desc', str(value), step + '-input')
    tap('应用', name=step + '-apply')


if args.install:
    print(adb('install', '-r', str(ROOT / 'app/build/outputs/apk/debug/app-debug.apk'), timeout=60), flush=True)
adb('logcat', '-c')
adb('shell', 'am', 'start', '-n', PACKAGE + '/.ui.MainActivity')
time.sleep(1)
check('覆盖安装为 1.0.1，未清除应用数据', 'versionName=1.0.1' in adb('shell', 'dumpsys', 'package', PACKAGE))
tree = dump('01-existing')
# 旧版 QA 专用模拟器此前已有中文设置和 Room 预设，覆盖安装后仍应可读。
check('旧版中文音色设置保留', '中文报数' in match(tree, PACKAGE + ':id/soundButton', 'resource-id').get('text'))
tap('练习预设', name='02-old-presets')
check('旧版 Room 预设仍可读', match(dump('02-existing-preset'), 'smoke-practice  ›') is not None)
adb('shell', 'input', 'keyevent', '4')
tempo(90, '03-tempo')
choose_sound('英文报数', '04-english')
check('英文音色可独立选择', '英文报数' in match(dump('04-selected'), PACKAGE + ':id/soundButton', 'resource-id').get('text'))
tap(match(dump('05-main'), PACKAGE + ':id/soundButton', 'resource-id').get('text'), name='05-preview-open')
tap('试听强、中、弱', name='05-preview-start')
time.sleep(3)
check('英文三档试听后面板可继续操作', match(dump('05-preview-finished'), '节拍音色') is not None)
screenshot('05-english-sound-sheet')
adb('shell', 'input', 'keyevent', '4')
tap('开始播放', 'content-desc', '06-play')
time.sleep(2)
check('英文报数 AudioTrack 播放可启动', match(dump('06-playing'), '停止播放', 'content-desc') is not None)
screenshot('06-english-playing')
tap('停止播放', 'content-desc', '06-stop')
tap('练习预设', name='07-presets')
replace('预设名称', 'content-desc', 'english-practice', '07-name')
adb('shell', 'input', 'keyevent', '4')
tap('保存当前练习', name='07-save')
check('英文练习可保存到 Room', match(dump('07-saved'), 'english-practice  ›') is not None)
adb('shell', 'input', 'keyevent', '4')
adb('shell', 'am', 'force-stop', PACKAGE)
adb('shell', 'am', 'start', '-n', PACKAGE + '/.ui.MainActivity')
check('进程重启后恢复英文音色', '英文报数' in match(dump('08-restored'), PACKAGE + ':id/soundButton', 'resource-id').get('text'))
tempo(320, '09-fast')
check('英文高速报数提示保护', match(dump('09-guard'), '当前速度无法完整报数') is not None)
tap('取消', name='09-cancel')
tap('设置', 'content-desc', '10-options')
tap('人声过快时自动使用电子短音', name='10-auto')
tap('保存设置', name='10-save')
tempo(320, '10-fast')
tap('开始播放', 'content-desc', '10-play')
time.sleep(2)
check('英文高速自动短音可播放', any('电子短音生效' in n.get('text', '') for n in dump('10-fallback').iter('node')))
tap('停止播放', 'content-desc', '10-stop')
# 载入刚存的练习应同时恢复语音、速度和关闭自动短音的设置。
tap('练习预设', name='11-presets')
tap('english-practice  ›', name='11-load')
tree = dump('11-loaded')
check('英文预设恢复语言与 90 BPM', '英文报数' in match(tree, PACKAGE + ':id/soundButton', 'resource-id').get('text')
      and match(tree, PACKAGE + ':id/bpm', 'resource-id').get('text') == '90')
choose_sound('中文报数', '12-chinese')
tap('开始播放', 'content-desc', '12-play')
time.sleep(1)
check('切回中文报数仍可播放', match(dump('12-chinese-playing'), '停止播放', 'content-desc') is not None)
tap('停止播放', 'content-desc', '12-stop')
choose_sound('英文报数', '13-final')
screenshot('13-english-main')
crash = adb('logcat', '-b', 'crash', '-d')
(OUTPUT / 'crash.log').write_text(crash, encoding='utf-8')
check('英文流程未产生崩溃日志', PACKAGE not in crash)
(OUTPUT / 'english-results.json').write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding='utf-8')
