package com.gdpatcher.io;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import java.io.*;

public class MainActivity extends Activity {
    private static final int PICK_APK = 1;
    private EditText urlInput;
    private TextView logView;
    private File inputApk;

    @Override 
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        
        // Создаем интерфейс вручную (без R)
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(24, 24, 24, 24);

        Button pickBtn = new Button(this);
        pickBtn.setText("Выбрать APK");
        
        urlInput = new EditText(this);
        urlInput.setHint("новый домен (макс 17 симв)");
        
        Button patchBtn = new Button(this);
        patchBtn.setText("Патчить и подписать");

        logView = new TextView(this);
        logView.setTextSize(12f);

        layout.addView(pickBtn);
        layout.addView(urlInput);
        layout.addView(patchBtn);
        
        ScrollView scroll = new ScrollView(this);
        scroll.addView(logView);
        layout.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(layout); // Устанавливаем созданный layout

        // Обработчики кнопок
        pickBtn.setOnClickListener(v -> {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("application/vnd.android.package-archive");
            startActivityForResult(i, PICK_APK);
        });

        patchBtn.setOnClickListener(v -> {
            if (inputApk == null) { log("Сначала выберите APK"); return; }
            String url = urlInput.getText().toString().trim();
            if (url.isEmpty()) { log("Введите URL"); return; }

            File output = new File(getExternalFilesDir(null), "patched_signed.apk");
            new Thread(() -> {
                try {
                    InputStream ks = getAssets().open("debug.jks");
                    ApkPatcher.patch(inputApk, output, url, ks, msg ->
                            runOnUiThread(() -> log(msg)));
                } catch (Exception e) {
                    runOnUiThread(() -> log("Ошибка: " + e.getMessage()));
                }
            }).start();
        });
    }

    @Override 
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == PICK_APK && res == RESULT_OK && data != null) {
            try {
                inputApk = new File(getExternalFilesDir(null), "input.apk");
                try (InputStream in = getContentResolver().openInputStream(data.getData());
                     OutputStream out = new FileOutputStream(inputApk)) {
                    byte[] buf = new byte[8192]; int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                log("APK загружен: " + inputApk.length() + " байт");
            } catch (Exception e) { log("Ошибка загрузки: " + e.getMessage()); }
        }
    }

    private void log(String s) { logView.append(s + "\n"); }
            }
