# 律动节拍器（Metronome）

一个自由度还挺高的 Java 原生 Android 离线节拍器。第一版围绕参考图实现浅色蓝紫柱形界面，适合日常音乐练习。

<p>
  <img src="artifacts/界面预览.png" alt="主界面预览" width="260" />
  <img src="artifacts/英文音色预览.png" alt="音色面板预览" width="260" />
</p>

**安装与基本使用**

当前测试版为 `1.0.1`，可在 [GitHub Releases](https://github.com/pyms305666/Metronome/releases) 下载 `律动节拍器-1.0.1-debug.apk`（本地打包产物位于 `artifacts/律动节拍器-1.0.1-debug.apk`），增加英文离线报数。可覆盖安装 1.0.0，保留设置和练习预设。应用最低支持 Android 8.0；用户实际环境为 Android 16，常用外放或蓝牙输出。已执行的系统版本和测试结果以 [开发进度与验证.md](开发进度与验证.md) 为准。此包使用开发调试签名，供个人安装体验和功能验收；正式发布版本另行配置发布签名。

- 点击柱子：在强、中、弱之间循环。长按柱子：独立静音/取消静音。
- 点击拍号：设置分子、分母和重音分组，例如 7/8 的 2+2+3。
- 6/8、9/8、12/8 等可按大拍计数，也可逐个八分音符慢练；BPM 下方始终显示计拍单位。
- 点击音符按钮：选择每拍 1、2、3、4、6、8 响。四分音符计拍时，对应四分、八分、三连、十六分、六连、三十二分。
- 拖动速度条、点击加减、长按加减或点击 BPM 数字直接输入 1—320。TAP 连续点击测速。
- 音色面板：电子、木鱼、中文报数、机械节拍器、鼓边、英文报数；可试听三档。
- 设置：总音量、细分音量、一小节预备拍、播放常亮及高速人声自动短音。
- 练习预设：保存完整设置，点击载入，长按删除；覆盖同名预设需确认。
- 播放后可以锁屏或切到后台，通知栏可停止。来电、音频焦点丢失或耳机断开时停止。

人声默认只读主拍，细分发电子短音。中文（Microsoft Huihui）和英文（Microsoft Zira，美式英语）均为离线系统合成语音 1—32，英文按 one、two、three……thirty-two 报数，不需要联网或安装系统 TTS。木鱼等为合成敲击音，并非真人录音或现场采样。每种语言按本小节实际读音长度独立检查速度，来不及读完时提示降低速度或改用电子音；可在设置中主动开启自动短音。

**项目结构**

- app/src/main/java/com/practice/metronome/domain：不可变参数、拍号验证、TAP。
- app/src/main/java/com/practice/metronome/audio：PCM 排拍、合成音色、报数加载、AudioTrack、试听。
- app/src/main/java/com/practice/metronome/service：后台播放、音频焦点、媒体通知、唤醒锁生命周期。
- app/src/main/java/com/practice/metronome/data：设置编解码、Room 预设数据库。
- app/src/main/java/com/practice/metronome/ui：XML 主界面、柱形编辑器、ViewModel 与底部面板。
- app/src/test：针对生产渲染器的节奏、混音及边界测试。
- artifacts/qa：模拟器截图、流程结果及日志。
- artifacts/audio：使用生产渲染器生成的 WAV 示例。

**构建与检查**

要求 JDK 17、Android SDK 35、Build Tools 35.0.0。Gradle Wrapper 固定为 8.11.1，Android Gradle Plugin 固定为 8.9.2。第一次构建需要下载依赖。

推荐 Windows 命令：

    $env:ANDROID_HOME = '你的 Android SDK 目录'
    python scripts/build.py :app:assembleDebug :app:testDebugUnitTest :app:lintDebug

build.py 优先使用 ANDROID_HOME / ANDROID_SDK_ROOT；本机未设置时，可发现相邻音乐播放器项目的现有 SDK，仅复用工具，不修改其源码。脚本为本项目和 SDK 创建两个临时 ASCII 盘符，构建结束恢复 local.properties 并释放盘符。

也可以用 Android Studio 打开本目录，在本机配置好 SDK 后构建 app 模块。local.properties 是本机配置，不进入源码包。

核心逻辑还可直接运行：

    python scripts/test_core.py

该命令使用 JDK 和已下载到 Gradle 缓存的 JUnit，在桌面离线渲染 30 分钟节拍数据；它不替代 Android 安装和真实出声测试。

报数音频已经内置，构建无需再次合成。需要重新生成时，本机 Windows 需安装 Microsoft Huihui Desktop 系统语音：

    powershell -NoProfile -ExecutionPolicy Bypass -File scripts/generate_voice.ps1

英文素材使用 Microsoft Zira Desktop，独立生成，保留已有中文素材：

    powershell -NoProfile -ExecutionPolicy Bypass -File scripts/generate_english_voice.ps1

英文试听示例为 artifacts/audio/voice-english-1-2-3-4.wav。Android 16 增量验证脚本为 scripts/qa_english.py；它在专用模拟器已有 1.0.0 中文设置和 smoke-practice 预设的基础上覆盖安装，不清除数据：

    python scripts/qa_english.py --serial emulator-5582 --install --output artifacts/qa-english-1.0.1

模拟器冒烟测试明确指定目标设备：

    python scripts/qa_android.py --serial emulator-5580 --install --smoke --reset

--reset 仅用于专用测试模拟器，会清除该设备中本应用的测试数据；日常安装不要添加此参数。所有自动点击坐标从实时 UI XML 获取。

**音频设计与验证边界**

声音以连续 PCM 块输出，事件按采样帧定位，通过保留小数帧避免逐次取整累积漂移。BPM 在主拍边界生效；拍号、细分、音色、强弱等在小节边界生效。界面显示待生效状态。若提前改变 BPM 会使旧人声挤压，则这组变更统一留到小节边界。

音频线程不读文件、查询数据库或解码。仅在用户实际变速的边界创建必要参数快照，常态渲染重用缓冲及混音槽。屏幕高亮根据音频输出时间戳/播放头更新。

后台播放采用 mediaPlayback 前台服务与播放期间的有界、续期唤醒锁。模拟器启动时禁用了宿主音频输出，因此模拟器结果证明界面、AudioTrack 和服务流程可运行，不证明外放听感、蓝牙延迟或真实手机间隔误差。具体证据与未验收项见 开发进度与验证.md。

后续规划中的渐进加速、间歇静音、练习定时、Swing 与用户导入音色尚未加入本版。

**开源协议**

本项目采用 [Apache License 2.0](LICENSE) 开源协议。
