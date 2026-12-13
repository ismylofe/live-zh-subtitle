package local.audiotest;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.util.Log;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class Main extends Activity {
    private final Handler handler = new Handler();
    private TextView status;
    private String language = "ja-JP";

    private final Runnable refresh = new Runnable() {
        public void run() {
            status.setText(Capture.status);
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 160, 48, 48);
        status = new TextView(this);
        status.setTextSize(22);
        Button stop = new Button(this);
        stop.setText("停止");
        stop.setOnClickListener(v -> stopService(new Intent(this, Capture.class)));
        box.addView(languageButton("日文影片", "ja-JP"));
        box.addView(languageButton("英文影片", "en-US"));
        box.addView(stop);
        box.addView(status);
        setContentView(box);
        handler.post(refresh);
        Capture.status += "\n翻譯模型準備中，第一次要下載，看到兩行「翻譯測試」就好了";
        // Self-check: translate one known sentence per language so a broken service shows up at once.
        for (String[] sample : new String[][] {{"ja-JP", "今日はいい天気ですね。"}, {"en-US", "The weather is nice today."}}) {
            new Zh(sample[0], text -> {
                Log.i("sub", "selfcheck " + sample[0] + " " + text);
                Capture.status += "\n翻譯測試：" + (text == null ? "失敗" : text);
            }).translate(sample[1]);
        }
    }

    private Button languageButton(String label, String code) {
        Button button = new Button(this);
        button.setText(label);
        button.setOnClickListener(v -> {
            if (!Settings.canDrawOverlays(this)) {
                Capture.status = "請開啟「顯示在其他應用程式上層」，返回後再按一次";
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
                return;
            }
            language = code;
            requestPermissions(new String[] {
                    "android.permission.RECORD_AUDIO", "android.permission.POST_NOTIFICATIONS"}, 1);
        });
        return button;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (checkSelfPermission("android.permission.RECORD_AUDIO") != 0) {
            Capture.status = "沒有錄音權限，無法測試";
            return;
        }
        MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
        // Android 14+ offers "single app" by default; we need the whole screen so X is included.
        startActivityForResult(Build.VERSION.SDK_INT >= 34
                ? manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                : manager.createScreenCaptureIntent(), 2);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result == RESULT_OK) {
            startForegroundService(new Intent(this, Capture.class).putExtra("result", result).putExtra("data", data)
                    .putExtra("language", language));
        } else {
            Capture.status = "你取消了授權";
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(refresh);
        super.onDestroy();
    }
}
