# Pre-generate English 1-32. Android playback uses bundled PCM, never runtime TTS.
# Keep this script ASCII-compatible so Windows PowerShell 5 can read it safely.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Speech
$taskRoot = Split-Path -Parent $PSScriptRoot
$taskOutput = Join-Path $taskRoot '.tools\voice-source-en'
New-Item -ItemType Directory -Force -Path $taskOutput | Out-Null
$taskSpeaker = New-Object System.Speech.Synthesis.SpeechSynthesizer
try {
    $taskSpeaker.SelectVoice('Microsoft Zira Desktop')
    $taskSpeaker.Rate = 4
    $taskFormat = New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(16000, [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)
    $taskNumbers = @('one','two','three','four','five','six','seven','eight','nine','ten',
        'eleven','twelve','thirteen','fourteen','fifteen','sixteen','seventeen','eighteen','nineteen','twenty',
        'twenty one','twenty two','twenty three','twenty four','twenty five','twenty six','twenty seven','twenty eight','twenty nine',
        'thirty','thirty one','thirty two')
    for ($taskIndex = 0; $taskIndex -lt $taskNumbers.Count; $taskIndex++) {
        $taskPath = Join-Path $taskOutput ('n{0:D2}.wav' -f ($taskIndex + 1))
        $taskSpeaker.SetOutputToWaveFile($taskPath, $taskFormat)
        $taskSpeaker.Speak($taskNumbers[$taskIndex])
        $taskSpeaker.SetOutputToNull()
    }
} finally {
    $taskSpeaker.Dispose()
}
python (Join-Path $PSScriptRoot 'prepare_voice.py') --source $taskOutput --destination (Join-Path $taskRoot 'app/src/main/assets/voice-en')
if ($LASTEXITCODE -ne 0) { throw 'English voice preprocessing failed' }
