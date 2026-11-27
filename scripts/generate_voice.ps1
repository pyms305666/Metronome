# 构建时预先生成离线中文数字素材，应用运行时完全不依赖 TTS 或网络。
# 微软系统合成语音用于第一版功能验证，后续可替换为真人录音。
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Speech
$taskRoot = Split-Path -Parent $PSScriptRoot
$taskOutput = Join-Path $taskRoot '.tools\voice-source'
New-Item -ItemType Directory -Force -Path $taskOutput | Out-Null
$taskSpeaker = New-Object System.Speech.Synthesis.SpeechSynthesizer
$taskSpeaker.SelectVoice('Microsoft Huihui Desktop')
$taskSpeaker.Rate = 4
$taskFormat = New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(16000, [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)
$taskNumbers = @('一','二','三','四','五','六','七','八','九','十','十一','十二','十三','十四','十五','十六','十七','十八','十九','二十','二十一','二十二','二十三','二十四','二十五','二十六','二十七','二十八','二十九','三十','三十一','三十二')
for ($taskIndex = 0; $taskIndex -lt $taskNumbers.Count; $taskIndex++) {
    $taskPath = Join-Path $taskOutput ('n{0:D2}.wav' -f ($taskIndex + 1))
    $taskSpeaker.SetOutputToWaveFile($taskPath, $taskFormat)
    $taskSpeaker.Speak($taskNumbers[$taskIndex])
    $taskSpeaker.SetOutputToNull()
}
$taskSpeaker.Dispose()
python (Join-Path $PSScriptRoot 'prepare_voice.py')
if ($LASTEXITCODE -ne 0) { throw '报数音频预处理失败' }
