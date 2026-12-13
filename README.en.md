[中文](README.md) | English | [日本語](README.ja.md)

# Live Chinese subtitles for video audio on Android (Japanese / English → Traditional Chinese)

Date of record: 2026-12-14

Watch Japanese or English videos in X and other apps, with headphones on, and read the original text and Traditional Chinese subtitles at the bottom of the screen.

## Current solution (implemented)

1. Capture other apps' playback with `MediaProjection` + `AudioPlaybackCapture` (audio only; the screen is not read and nothing is stored).
2. Pipe the audio into the Android on-device `SpeechRecognizer` (`EXTRA_AUDIO_SOURCE`, segmented session).
3. Translate to Chinese with on-device ML Kit, then convert to Traditional with ICU `Hans-Hant`.
4. Show both in a floating overlay; touches pass through to the app below.

Tested (Galaxy Z Fold8, Android API 37): audio from X videos is captured, original captions appear, Japanese and English test sentences translate, and the user reports it is usable on real videos.
Not measured: translation delay, recognition and translation accuracy, battery use.

## Options compared

Items not marked "implemented" were only researched or reasoned about, not tested.

| Part | Option | Notes |
|---|---|---|
| Audio | AudioPlaybackCapture (implemented) | Works with headphones; needs screen-share consent each time; apps can refuse capture |
| Audio | Microphone picking up the speaker | No screen-share consent; no headphones; sensitive to noise |
| Audio | Shizuku / shell privileges | Needs debugging enabled; higher security risk |
| Recognition | Android on-device recognizer (implemented) | No extra library; Japanese/English switched by hand |
| Recognition | sherpa-onnx with open models | Choice of model; larger app |
| Translation | ML Kit (implemented) | Light; offline after model download; Simplified output needs conversion |
| Translation | Samsung system translation service | Tested: returns an error to third-party apps |
| Translation | On-device LLMs such as Hy-MT2, TranslateGemma | Possibly more fluent; about 1 GB or more; more battery; check licences |
| Translation | Home PC or cloud API | Possibly better; needs a connection; cloud may cost money |

## Privacy and security

- The app has the internet permission so ML Kit can download models; ML Kit itself may send usage statistics.
- Screen-share consent technically allows seeing the whole screen; this code never reads it. Press Stop when done.
- Never install a similar app because someone else tells you to.

## Build

Needs Android SDK 37, a JDK (the one in Android Studio works) and Gradle 9.9.3. Bring your own signing key:

```
keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias key -keyalg RSA -validity 3650 -dname CN=debug
gradle assembleDebug
```
