中文 | [English](README.en.md) | [日本語](README.ja.md)

# Android 影片即時中文字幕（日文／英文 → 繁體中文）

記錄日期：2026-12-14

看 X 等 App 的日文、英文影片時，戴著耳機也能在畫面下方看到原文與繁體中文字幕。

## 目前方案（已實作）

1. 用 `MediaProjection` + `AudioPlaybackCapture` 擷取其他 App 播放的聲音（只取聲音，不讀畫面、不存檔）。
2. 把音訊經管線送進 Android 裝置端 `SpeechRecognizer`（`EXTRA_AUDIO_SOURCE`、分段辨識）。
3. 用 ML Kit 裝置端翻譯成中文，再以 ICU `Hans-Hant` 轉成繁體。
4. 用懸浮視窗顯示原文與中文，觸控會穿透到下層 App。

實測（Galaxy Z Fold8，Android API 37）：X 影片聲音擷取得到、原文字幕可顯示、日英測試句翻譯成功、使用者實際看影片回報可用。
尚未量測：翻譯延遲、辨識與翻譯的正確率、耗電。

## 可行方案比較

以下未標「已實作」的項目都只查過資料或推論，沒有實測。

| 部分 | 方案 | 說明 |
|---|---|---|
| 取得聲音 | AudioPlaybackCapture（已實作） | 戴耳機可用；每次要授權分享畫面；App 可以拒絕被擷取 |
| 取得聲音 | 麥克風收喇叭聲音 | 不需分享授權；不能戴耳機，易受環境干擾 |
| 取得聲音 | Shizuku／shell 權限 | 需開偵錯功能，安全風險較高 |
| 語音辨識 | Android 裝置端辨識（已實作） | 免額外函式庫；日、英要手動切換 |
| 語音辨識 | sherpa-onnx 搭配開源模型 | 模型自選；App 較大 |
| 翻譯 | ML Kit（已實作） | 輕量、模型下載後離線翻譯；輸出簡體需轉繁 |
| 翻譯 | 三星系統翻譯服務 | 實測第三方 App 呼叫回傳錯誤 |
| 翻譯 | Hy-MT2、TranslateGemma 等裝置端大模型 | 可能較通順；約 1 GB 以上、較耗電；注意授權條款 |
| 翻譯 | 家中電腦或雲端 API | 品質可能較好；需連線，雲端可能收費 |

## 隱私與安全

- App 有網路權限，用途是讓 ML Kit 下載翻譯模型；ML Kit 本身可能回傳使用統計。
- 分享畫面授權在系統層面允許看整個畫面，本程式沒有讀取畫面的程式碼。用完請按「停止」。
- 不要安裝別人叫你裝的同類 App。

## 編譯

需要 Android SDK 37、JDK（Android Studio 內附即可）、Gradle 9.9.3。自備簽章金鑰：

```
keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias key -keyalg RSA -validity 3650 -dname CN=debug
gradle assembleDebug
```
