"""对同一测试模拟器检查小屏/大字/横屏，结束后恢复该模拟器显示设置。"""
from qa_android import adb, dump, tap, screenshot, match, check, results, OUTPUT, PACKAGE
import json
import time

try:
    adb('shell', 'am', 'start', '-n', PACKAGE + '/.ui.MainActivity')
    adb('shell', 'wm', 'size', '720x1280')
    adb('shell', 'wm', 'density', '320')
    time.sleep(.7)
    screenshot('11-small-screen-top')
    tap('开始播放', 'content-desc', '11-small-play')
    screenshot('11-small-screen-controls')
    check('360x640dp 小屏滚动后能开始播放', match(dump('11-small-playing'), '停止播放', 'content-desc') is not None)
    tap('停止播放', 'content-desc', '11-small-stop')
    adb('shell', 'wm', 'size', 'reset')
    adb('shell', 'wm', 'density', 'reset')
    adb('shell', 'settings', 'put', 'system', 'font_scale', '1.3')
    time.sleep(.7)
    screenshot('12-large-font')
    tap('设置', 'content-desc', '12-large-settings')
    check('放大字体后仍可打开设置', match(dump('12-options'), '练习设置') is not None)
    adb('shell', 'input', 'keyevent', '4')
    adb('shell', 'settings', 'put', 'system', 'font_scale', '1.0')
    adb('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0')
    adb('shell', 'settings', 'put', 'system', 'user_rotation', '1')
    time.sleep(.7)
    screenshot('13-landscape-top')
    tap('开始播放', 'content-desc', '13-landscape-play')
    check('横屏滚动后仍可开始播放', match(dump('13-landscape-playing'), '停止播放', 'content-desc') is not None)
    screenshot('13-landscape-controls')
    tap('停止播放', 'content-desc', '13-landscape-stop')
finally:
    adb('shell', 'wm', 'size', 'reset')
    adb('shell', 'wm', 'density', 'reset')
    adb('shell', 'settings', 'put', 'system', 'font_scale', '1.0')
    adb('shell', 'settings', 'put', 'system', 'user_rotation', '0')
    adb('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '1')
    (OUTPUT / 'layout-results.json').write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding='utf-8')
