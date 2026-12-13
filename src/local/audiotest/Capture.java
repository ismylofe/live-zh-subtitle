package local.audiotest;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.speech.ModelDownloadListener;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;

/** Feeds other apps' playback into the on-device recognizer and floats the text. Nothing is stored. */
public class Capture extends Service implements RecognitionListener {
    static volatile String status = "選語言開始，再去 X 播影片（可戴耳機）";
    private static final String TAG = "sub";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private volatile boolean running;
    private volatile OutputStream sink;
    private ParcelFileDescriptor source;
    private MediaProjection projection;
    private SpeechRecognizer recognizer;
    private TextView overlay;
    private String language;
    private Zh zh;
    private String original = "", chinese = "";

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (running || intent == null) return START_NOT_STICKY;
        language = intent.getStringExtra("language");
        getSystemService(NotificationManager.class)
                .createNotificationChannel(new NotificationChannel("t", "test", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "t").setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("字幕測試執行中").build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        try {
            projection = getSystemService(MediaProjectionManager.class)
                    .getMediaProjection(intent.getIntExtra("result", 0), intent.getParcelableExtra("data"));
            AudioRecord record = new AudioRecord.Builder()
                    .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
                    .setAudioPlaybackCaptureConfig(new AudioPlaybackCaptureConfiguration.Builder(projection)
                            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                            .addMatchingUsage(AudioAttributes.USAGE_GAME)
                            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build())
                    .build();
            addOverlay();
            zh = new Zh(language, text -> {
                chinese = text == null ? "（中文翻譯無法使用）" : tail(text);
                show(original + "\n" + chinese);
            });
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
            recognizer.setRecognitionListener(this);
            record.startRecording();
            running = true;
            listen();
            new Thread(() -> pump(record)).start();
        } catch (Exception e) {
            Log.e(TAG, "start failed", e);
            status = "啟動失敗：" + e;
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private void addOverlay() {
        overlay = new TextView(this);
        overlay.setTextSize(20);
        overlay.setTextColor(Color.WHITE);
        overlay.setBackgroundColor(Color.BLACK);
        overlay.setPadding(32, 16, 32, 16);
        overlay.setText("等待聲音…");
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(-1, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.BOTTOM;
        params.y = 200;
        params.alpha = 0.8f; // above this Android blocks touches from passing through to X
        getSystemService(WindowManager.class).addView(overlay, params);
    }

    private void listen() {
        if (!running) return;
        closePipe();
        try {
            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            source = pipe[0];
            sink = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1]);
        } catch (IOException e) {
            show("無法建立音訊管線：" + e);
            return;
        }
        recognizer.startListening(request()
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, source)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16000)
                .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE));
    }

    private Intent request() {
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language);
    }

    private void pump(AudioRecord record) {
        byte[] buffer = new byte[3200]; // 0.1 s
        while (running) {
            int count = record.read(buffer, 0, buffer.length);
            if (count <= 0) break;
            OutputStream out = sink;
            try {
                if (out != null) out.write(buffer, 0, count);
            } catch (IOException e) {
                // The recognizer closed this session; listen() opens the next pipe.
            }
        }
        record.release();
    }

    private void closePipe() {
        try {
            if (source != null) source.close();
            if (sink != null) sink.close();
        } catch (IOException e) {
            Log.w(TAG, "close pipe", e);
        }
    }

    private void show(String text) {
        status = text;
        if (overlay != null) overlay.setText(text);
    }

    private void showResult(Bundle bundle, String kind) {
        ArrayList<String> texts = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (texts == null || texts.isEmpty() || texts.get(0).isEmpty()) return;
        String text = texts.get(0);
        Log.i(TAG, kind + " length=" + text.length());
        original = tail(text);
        show(original + "\n" + chinese);
        zh.translate(text);
    }

    private static String tail(String text) {
        return text.length() > 80 ? text.substring(text.length() - 80) : text;
    }

    private void restart() {
        handler.removeCallbacksAndMessages(null);
        handler.postDelayed(this::listen, 500);
    }

    @Override public void onPartialResults(Bundle b) { showResult(b, "partial"); }
    @Override public void onSegmentResults(Bundle b) { showResult(b, "segment"); }
    @Override public void onResults(Bundle b) { showResult(b, "final"); restart(); }
    @Override public void onEndOfSegmentedSession() { restart(); }

    @Override
    public void onError(int error) {
        Log.w(TAG, "error " + error);
        if (error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) {
            show("需要下載 " + language + " 語音套件，請在跳出的視窗同意，完成後停止再開始");
            recognizer.triggerModelDownload(request(), getMainExecutor(), new ModelDownloadListener() {
                @Override public void onProgress(int percent) {
                    Log.i(TAG, "download " + percent);
                    show(language + " 語音套件下載中 " + percent + "%");
                }
                @Override public void onSuccess() {
                    Log.i(TAG, "download done");
                    show("下載完成，開始辨識");
                    restart();
                }
                @Override public void onScheduled() {
                    Log.i(TAG, "download scheduled");
                    show("系統已排程下載（沒有進度可看）。請保持 Wi-Fi，幾分鐘後按停止再開始");
                }
                @Override public void onError(int code) {
                    Log.w(TAG, "download error " + code);
                    show("下載失敗（錯誤 " + code + "）");
                }
            });
        } else if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
                || error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            show("手機的離線辨識無法使用（錯誤 " + error + "）");
        } else {
            if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                show("辨識錯誤 " + error + "，重試中");
            }
            restart();
        }
    }

    @Override public void onReadyForSpeech(Bundle params) { Log.i(TAG, "ready"); }
    @Override public void onBeginningOfSpeech() { }
    @Override public void onRmsChanged(float rms) { }
    @Override public void onBufferReceived(byte[] buffer) { }
    @Override public void onEndOfSpeech() { }
    @Override public void onEvent(int type, Bundle params) { }

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        if (recognizer != null) recognizer.destroy();
        if (zh != null) zh.close();
        closePipe();
        if (overlay != null) getSystemService(WindowManager.class).removeView(overlay);
        if (projection != null) projection.stop();
        status = "已停止";
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
