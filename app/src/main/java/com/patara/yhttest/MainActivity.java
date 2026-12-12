package com.patara.yhttest;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.graphics.Typeface;
import android.text.InputType;
import android.widget.*;

public class MainActivity extends Activity {
    private EditText secretInput;
    private TextView output;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
        updateStatus();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1001);
        }
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(26, 34, 26, 24);
        root.setBackgroundColor(0xFFF2F5F8);

        TextView title = new TextView(this);
        title.setText("İSTANBUL YHT CANLI TAKİP");
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(0xFF14243A);
        root.addView(title);

        TextView description = new TextView(this);
        description.setText("Telefonun TCDD'den canlı varış bilgilerini alır ve güvenli bağlantıyla takip sunucusuna gönderir. Bostancı ve Söğütlüçeşme gelen seferleri izlenir.");
        description.setTextSize(14);
        description.setTextColor(0xFF344454);
        description.setPadding(0, 12, 0, 18);
        root.addView(description);

        TextView keyLabel = new TextView(this);
        keyLabel.setText("İLK KURULUM — AKTARIM ANAHTARI");
        keyLabel.setTextSize(12);
        keyLabel.setTypeface(null, Typeface.BOLD);
        keyLabel.setTextColor(0xFF25384D);
        keyLabel.setPadding(0, 18, 0, 6);
        root.addView(keyLabel);

        secretInput = new EditText(this);
        secretInput.setSingleLine(true);
        secretInput.setTextSize(14);
        secretInput.setHint("Sana verilen aktarım anahtarını yapıştır");
        secretInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        root.addView(secretInput, new LinearLayout.LayoutParams(-1, -2));

        Button saveButton = new Button(this);
        saveButton.setText("ANAHTARI GÜVENLİ KAYDET");
        root.addView(saveButton, new LinearLayout.LayoutParams(-1, -2));
        saveButton.setOnClickListener(v -> saveSecret());

        Button startButton = new Button(this);
        startButton.setText("CANLI TAKİBİ BAŞLAT");
        startButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF1B6B50));
        startButton.setTextColor(0xFFFFFFFF);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = 12;
        root.addView(startButton, bp);
        startButton.setOnClickListener(v -> startTracking());

        Button stopButton = new Button(this);
        stopButton.setText("TAKİBİ DURDUR");
        root.addView(stopButton, new LinearLayout.LayoutParams(-1, -2));
        stopButton.setOnClickListener(v -> {
            stopService(new Intent(this, TrainSyncService.class));
            RelayConfig.setStatus(this, "Takip kullanıcı tarafından durduruldu.");
            updateStatus();
        });

        TextView hint = new TextView(this);
        hint.setText("Takip çalışırken kalıcı bildirim görünür. Veriler yaklaşık 2 dakikada bir gönderilir. Uygulama arka plandayken de bildirimi kapatma; pil tasarrufu uygulamayı durdurabilir.");
        hint.setTextSize(12);
        hint.setTextColor(0xFF5A6C80);
        hint.setPadding(0, 14, 0, 12);
        root.addView(hint);

        TextView statusTitle = new TextView(this);
        statusTitle.setText("SON DURUM");
        statusTitle.setTextSize(12);
        statusTitle.setTypeface(null, Typeface.BOLD);
        statusTitle.setTextColor(0xFF25384D);
        root.addView(statusTitle);

        output = new TextView(this);
        output.setTextSize(13);
        output.setTextColor(0xFF17212B);
        output.setTextIsSelectable(true);
        output.setPadding(0, 8, 0, 12);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(output);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private void saveSecret() {
        String value = secretInput.getText().toString().trim();
        if (value.length() < 32) {
            Toast.makeText(this, "Aktarım anahtarı eksik veya hatalı.", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            RelayConfig.saveSecret(this, value);
            secretInput.setText("");
            secretInput.setHint("Anahtar güvenli şekilde kaydedildi");
            Toast.makeText(this, "Aktarım anahtarı güvenli kaydedildi.", Toast.LENGTH_SHORT).show();
            updateStatus();
        } catch (Exception e) {
            Toast.makeText(this, "Anahtar kaydedilemedi: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void startTracking() {
        String entered = secretInput.getText().toString().trim();
        if (!entered.isEmpty()) {
            try {
                if (entered.length() < 32) throw new IllegalArgumentException("Anahtar çok kısa.");
                RelayConfig.saveSecret(this, entered);
                secretInput.setText("");
            } catch (Exception e) {
                Toast.makeText(this, "Anahtar kaydedilemedi: " + e.getMessage(), Toast.LENGTH_LONG).show();
                return;
            }
        }
        if (RelayConfig.getSecret(this).isEmpty()) {
            Toast.makeText(this, "Önce aktarım anahtarını kaydet.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent service = new Intent(this, TrainSyncService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service);
        else startService(service);
        RelayConfig.setStatus(this, "Canlı takip başlatıldı. İlk TCDD sorgusu yapılıyor…");
        updateStatus();
    }

    private void updateStatus() {
        if (output == null) return;
        boolean configured = !RelayConfig.getSecret(this).isEmpty();
        String saved = RelayConfig.getStatus(this);
        output.setText((configured ? "Aktarım anahtarı: KAYITLI\n" : "Aktarım anahtarı: HENÜZ KAYDEDİLMEDİ\n")
            + "\n" + (saved.isEmpty() ? "Henüz veri gönderilmedi." : saved)
            + "\n\nTakip sunucusu:\nhttps://istanbul-yht-takip.28berat28.workers.dev/");
    }

    @Override protected void onResume() {
        super.onResume();
        updateStatus();
    }
}
