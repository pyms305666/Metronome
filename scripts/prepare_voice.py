"""统一报数 WAV 为 48kHz/16bit/单声道，去掉多余前后静音并校准峰值。

仅处理语音资产，不改动参考图片。原始系统语音保留在 .tools/voice-source。
"""
from pathlib import Path
from array import array
import json
import math
import wave
import argparse

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--source", type=Path, default=root / ".tools/voice-source")
parser.add_argument("--destination", type=Path, default=root / "app/src/main/assets/voice")
args = parser.parse_args()
destination = args.destination
destination.mkdir(parents=True, exist_ok=True)
metadata = {}
for index in range(1, 33):
    name = f"n{index:02}.wav"
    with wave.open(str(args.source / name), "rb") as source:
        rate = source.getframerate()
        assert source.getsampwidth() == 2 and source.getnchannels() == 1
        data = array("h", source.readframes(source.getnframes()))
    threshold = max(100, max(abs(x) for x in data) * .025)
    audible = [i for i, x in enumerate(data) if abs(x) >= threshold]
    start, end = max(0, audible[0] - 32), min(len(data), audible[-1] + 80)
    data = data[start:end]
    mean = sum(data) / len(data)
    peak = max(abs(x - mean) for x in data)
    length = math.ceil(len(data) * 48000 / rate)
    result = array("h")
    for i in range(length):
        position = i * rate / 48000
        left = min(int(position), len(data) - 1)
        right = min(left + 1, len(data) - 1)
        fraction = position - left
        value = (data[left] * (1 - fraction) + data[right] * fraction - mean) / peak * 26000
        # 约 1ms 的淡入淡出消除截取边缘的爆音，不裁掉数字主体。
        envelope = min(1, i / 48, (length - 1 - i) / 48)
        result.append(round(value * envelope))
    with wave.open(str(destination / name), "wb") as output:
        output.setparams((1, 2, 48000, 0, "NONE", "not compressed"))
        output.writeframes(result.tobytes())
    metadata[name] = round(length / 48, 2)
(destination / "durations-ms.json").write_text(json.dumps(metadata, indent=2), encoding="utf-8")
print(f"已生成 {len(metadata)} 个离线报数到 {destination}，时长 {min(metadata.values())}—{max(metadata.values())}ms")
