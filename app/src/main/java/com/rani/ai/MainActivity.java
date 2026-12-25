
package com.rani.ai;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.graphics.Color;

public class MainActivity extends Activity {

    private TextView statusText;
    private Button toggleButton;
    private boolean assistantEnabled = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        createInterface();
        requestAudioPermission();
    }

    private void createInterface() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(32, 32, 32, 32);
        layout.setBackgroundColor(Color.rgb(20, 24, 35));

        TextView title = new TextView(this);
        title.setText("RANI AI");
        title.setTextSize(32);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);

        statusText = new TextView(this);
        statusText.setText("دستیار خاموش است");
        statusText.setTextSize(18);
        statusText.setTextColor(Color.LTGRAY);
        statusText.setGravity(Gravity.CENTER);
        statusText.setPadding(0, 40, 0, 40);

        toggleButton = new Button(this);
        toggleButton.setText("روشن کردن رانی");
        toggleButton.setOnClickListener(v -> toggleAssistant());

        layout.addView(title);
        layout.addView(statusText);
        layout.addView(toggleButton);

        setContentView(layout);
    }

    private void requestAudioPermission() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.RECORD_AUDIO}, 100);
        }
    }

    private void toggleAssistant() {
        if (!assistantEnabled) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED) {
                requestAudioPermission();
                statusText.setText("ابتدا اجازه میکروفون را بده");
                return;
            }

            try {
                Intent intent = new Intent(this, VoiceService.class);

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent);
                } else {
                    startService(intent);
                }

                assistantEnabled = true;
                statusText.setText("رانی روشن است");
                toggleButton.setText("خاموش کردن رانی");

            } catch (Exception e) {
                statusText.setText("خطا در اجرای سرویس رانی");
            }

        } else {
            Intent intent = new Intent(this, VoiceService.class);
            stopService(intent);

            assistantEnabled = false;
            statusText.setText("رانی خاموش است");
            toggleButton.setText("روشن کردن رانی");
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode, permissions, grantResults);

        if (requestCode == 100
                && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            statusText.setText("مجوز میکروفون داده شد؛ رانی آماده است");
        } else if (requestCode == 100) {
            statusText.setText("مجوز میکروفون داده نشد");
        }
    }
}
