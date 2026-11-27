"""在最终 APK 上验证独立静音、自定义分组、音色、锁屏和通知更新。"""
from qa_android import adb, dump, tap, screenshot, match, check, replace, center, results, OUTPUT, PACKAGE, ROOT, args
import json
import time

if args.install:
    print(adb('install', '-r', str(ROOT / 'app/build/outputs/apk/debug/app-debug.apk'), timeout=60), flush=True)
adb('shell', 'am', 'force-stop', PACKAGE)
adb('shell', 'am', 'start', '-n', PACKAGE + '/.ui.MainActivity')
time.sleep(.5)

# 上个完整冒烟流程留下 6/8 慢练；测试三档之外的独立静音。
tree = dump('14-before-mute')
node = match(tree, '第1拍，强，点击切换强弱，长按静音', 'content-desc')
x, y = center(node)
adb('shell', 'input', 'swipe', str(x), str(y), str(x), str(y), '800')
check('长按静音独立于三档强弱', match(dump('14-muted'), '第1拍，静音，点击切换强弱，长按静音', 'content-desc') is not None)
adb('shell', 'input', 'swipe', str(x), str(y), str(x), str(y), '800')

tap('6/8 拍', name='15-custom-open')
replace('拍号分子（1—32）', 'content-desc', '7', '15-custom-numerator')
replace('重音分组（总和等于分子）', 'content-desc', '2+2+3', '15-custom-groups')
adb('shell', 'input', 'keyevent', '4')
tap('应用拍号', name='15-custom-apply')
tree = dump('15-seven-eight'); screenshot('15-seven-eight')
check('自定义 7/8 的 2+2+3 重音正确', match(tree, '第3拍，中，点击切换强弱，长按静音', 'content-desc') is not None
      and match(tree, '第5拍，中，点击切换强弱，长按静音', 'content-desc') is not None)

# 在 120 BPM 检查人声和木鱼的运行路径。
tap('输入 BPM', 'content-desc', '16-tempo-open')
replace('输入 BPM 数值', 'content-desc', '120', '16-tempo-value')
tap('应用', name='16-tempo-apply')
tap('音色 · 电子滴答  ›', name='16-sound-open')
tap('木鱼', name='16-wood-choice')
tap('使用所选音色', name='16-wood-apply')
tap('开始播放', 'content-desc', '16-wood-start')
check('木鱼音色可播放', match(dump('16-wood-playing'), '停止播放', 'content-desc') is not None)
tap('停止播放', 'content-desc', '16-wood-stop')
tap('音色 · 木鱼  ›', name='17-sound-open')
tap('中文报数', name='17-voice-choice')
tap('使用所选音色', name='17-voice-apply')
tap('开始播放', 'content-desc', '17-voice-start')
check('离线中文报数可启动', match(dump('17-voice-playing'), '停止播放', 'content-desc') is not None)
adb('shell', 'input', 'keyevent', '223')
time.sleep(2)
services = adb('shell', 'dumpsys', 'activity', 'services', PACKAGE)
check('模拟器熄屏后服务保持前台播放', 'isForeground=true' in services)
(OUTPUT / '17-screen-off-service.txt').write_text(services, encoding='utf-8')
adb('shell', 'input', 'keyevent', '224')
adb('shell', 'wm', 'dismiss-keyguard')
adb('shell', 'am', 'start', '-n', PACKAGE + '/.ui.MainActivity')
tap('输入 BPM', 'content-desc', '18-notification-tempo-open')
replace('输入 BPM 数值', 'content-desc', '100', '18-notification-tempo-value')
tap('应用', name='18-notification-tempo-apply')
time.sleep(2)
notifications = adb('shell', 'dumpsys', 'notification', '--noredact')
(OUTPUT / '18-notifications.txt').write_text(notifications, encoding='utf-8')
check('通知随实际生效 BPM 更新', '100 BPM' in notifications)
tap('停止播放', 'content-desc', '18-stop')

(OUTPUT / 'extra-results.json').write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding='utf-8')
(OUTPUT / 'crash.log').write_text(adb('logcat', '-b', 'crash', '-d'), encoding='utf-8')
print(json.dumps(results, ensure_ascii=False), flush=True)
