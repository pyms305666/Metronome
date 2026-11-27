"""验证六种音色的三档试听入口与释放流程；不声称模拟器进行了真人听感验收。"""
from qa_android import adb, dump, tap, match, check, results, OUTPUT, PACKAGE
import json
import time

adb('shell', 'am', 'start', '-n', PACKAGE + '/.ui.MainActivity')
for name in ['电子滴答', '木鱼', '中文报数', '机械节拍器', '鼓边', '英文报数']:
    # 每轮重开面板，避免上一轮滚到底部后下一项处于上方不可见区域。
    tree = dump('20-preview-main-' + name)
    sound = match(tree, PACKAGE + ':id/soundButton', 'resource-id')
    tap(sound.get('text'), name='20-preview-open-' + name)
    tap(name, name='20-preview-' + name)
    tap('试听强、中、弱', name='20-preview-start-' + name)
    time.sleep(2)
    check(name + '试听后应用保持运行', bool(adb('shell', 'pidof', PACKAGE).strip()))
    # 面板仍然存在，且没有异常结束回到桌面。
    match(dump('20-preview-finished-' + name), '节拍音色')
    adb('shell', 'input', 'keyevent', '4')
(OUTPUT / 'preview-results.json').write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding='utf-8')
(OUTPUT / 'crash.log').write_text(adb('logcat', '-b', 'crash', '-d'), encoding='utf-8')
