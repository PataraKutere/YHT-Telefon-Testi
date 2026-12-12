package com.patara.yhttest;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class MainActivity extends Activity {
    private static final String WORKER = "https://istanbul-yht-takip.28berat28.workers.dev";
    private static final long ARRIVAL_REFRESH_MS = 20000L;

    private EditText secretInput;
    private TextView output, feedStatus, summary;
    private LinearLayout trainList;
    private Button serverButton, refreshButton, bostanciButton, sogutButton;
    private String selectedStation = "SOGUTLUCESME";
    private boolean arrivalsLoading = false;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable statusRefresh = new Runnable() {
        @Override public void run() {
            updateStatus();
            uiHandler.postDelayed(this, 2500L);
        }
    };
    private final Runnable arrivalRefresh = new Runnable() {
        @Override public void run() {
            loadArrivals();
            uiHandler.postDelayed(this, ARRIVAL_REFRESH_MS);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildScreen();
        updateStatus();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1001);
        }
    }

    private void buildScreen() {
        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        page.setBackgroundColor(0xFFF1F4F8);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(20, 24, 20, 28);
        page.addView(root);

        TextView eyebrow = text("İSTANBUL  ·  YHT CANLI TAKİP", 11, 0xFFB27A32, true);
        root.addView(eyebrow);

        TextView title = text("Gelen trenler", 27, 0xFF17283D, true);
        LinearLayout.LayoutParams titleLp = params(-1, -2);
        titleLp.topMargin = 4;
        root.addView(title, titleLp);

        TextView subtitle = text("Söğütlüçeşme ve Bostancı · TCDD canlı varış ve rötar", 13, 0xFF617187, false);
        root.addView(subtitle);

        LinearLayout stationRow = new LinearLayout(this);
        stationRow.setOrientation(LinearLayout.HORIZONTAL);
        stationRow.setGravity(Gravity.CENTER);
        stationRow.setPadding(0, 18, 0, 8);
        bostanciButton = stationButton("BOSTANCI", "BOSTANCI");
        sogutButton = stationButton("SÖĞÜTLÜÇEŞME", "SOGUTLUCESME");
        LinearLayout.LayoutParams stationLp = new LinearLayout.LayoutParams(0, dp(46), 1);
        stationLp.rightMargin = dp(6);
        stationRow.addView(sogutButton, stationLp);
        LinearLayout.LayoutParams stationLp2 = new LinearLayout.LayoutParams(0, dp(46), 1);
        stationLp2.leftMargin = dp(6);
        stationRow.addView(bostanciButton, stationLp2);
        root.addView(stationRow);
        updateStationButtons();

        LinearLayout feedRow = new LinearLayout(this);
        feedRow.setOrientation(LinearLayout.HORIZONTAL);
        feedRow.setGravity(Gravity.CENTER_VERTICAL);
        feedRow.setPadding(0, 7, 0, 5);
        feedStatus = text("Sunucudan canlı seferler alınıyor…", 12, 0xFF617187, false);
        feedRow.addView(feedStatus, new LinearLayout.LayoutParams(0, -2, 1));
        refreshButton = new Button(this);
        refreshButton.setText("YENİLE");
        refreshButton.setTextSize(11);
        refreshButton.setOnClickListener(v -> loadArrivals());
        feedRow.addView(refreshButton, new LinearLayout.LayoutParams(-2, dp(42)));
        root.addView(feedRow);

        summary = text("Sefer verileri bekleniyor…", 13, 0xFF24384F, true);
        summary.setPadding(dp(2), dp(8), dp(2), dp(10));
        root.addView(summary);

        trainList = new LinearLayout(this);
        trainList.setOrientation(LinearLayout.VERTICAL);
        root.addView(trainList);
        showMessage("Seferler yükleniyor…");

        TextView transferHeading = text("AKTARIM AYARLARI", 12, 0xFF344A63, true);
        transferHeading.setPadding(0, dp(22), 0, dp(4));
        root.addView(transferHeading);

        TextView description = text("TCDD verisini telefonundan sunucuya aktarmak için anahtarını bir kez kaydet ve canlı takibi başlat.", 12, 0xFF69798D, false);
        root.addView(description);

        secretInput = new EditText(this);
        secretInput.setSingleLine(true);
        secretInput.setTextSize(14);
        secretInput.setHint("Aktarım anahtarı");
        secretInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        root.addView(secretInput, params(-1, -2));

        Button saveButton = new Button(this);
        saveButton.setText("AKTARIM ANAHTARINI KAYDET");
        root.addView(saveButton, params(-1, -2));
        saveButton.setOnClickListener(v -> saveSecret());

        Button startButton = new Button(this);
        startButton.setText("CANLI AKTARIMI BAŞLAT");
        startButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF176B50));
        startButton.setTextColor(0xFFFFFFFF);
        LinearLayout.LayoutParams startLp = params(-1, -2);
        startLp.topMargin = dp(5);
        root.addView(startButton, startLp);
        startButton.setOnClickListener(v -> startTracking());

        Button stopButton = new Button(this);
        stopButton.setText("AKTARIMI DURDUR");
        root.addView(stopButton, params(-1, -2));
        stopButton.setOnClickListener(v -> {
            stopService(new Intent(this, TrainSyncService.class));
            RelayConfig.setStatus(this, "Aktarım kullanıcı tarafından durduruldu.");
            updateStatus();
        });

        serverButton = new Button(this);
        serverButton.setText("SUNUCU DURUMUNU KONTROL ET");
        root.addView(serverButton, params(-1, -2));
        serverButton.setOnClickListener(v -> checkServer());

        Button siteButton = new Button(this);
        siteButton.setText("WEB SİTESİNİ AÇ");
        root.addView(siteButton, params(-1, -2));
        siteButton.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(WORKER))));

        TextView statusHeading = text("AKTARIM DURUMU", 12, 0xFF344A63, true);
        statusHeading.setPadding(0, dp(16), 0, dp(5));
        root.addView(statusHeading);

        output = text("Henüz aktarım yapılmadı.", 12, 0xFF52647A, false);
        output.setTextIsSelectable(true);
        output.setPadding(dp(12), dp(12), dp(12), dp(12));
        output.setBackground(cardBackground(0xFFFFFFFF, 0xFFDCE3EC));
        root.addView(output);

        TextView footer = text("Sefer listesi sunucudan otomatik yenilenir. Beklenen varış ve rötar yalnızca güncel TCDD canlı kaydı varsa gösterilir; veri yoksa tahmin üretilmez.", 11, 0xFF7A8797, false);
        footer.setPadding(0, dp(16), 0, 0);
        root.addView(footer);

        setContentView(page);
    }

    private Button stationButton(String label, String station) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(11);
        b.setAllCaps(false);
        b.setOnClickListener(v -> {
            if (!selectedStation.equals(station)) {
                selectedStation = station;
                updateStationButtons();
                loadArrivals();
            }
        });
        return b;
    }

    private void updateStationButtons() {
        if (bostanciButton == null || sogutButton == null) return;
        int active = 0xFF203B58;
        int inactive = 0xFFE1E7EF;
        bostanciButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
            selectedStation.equals("BOSTANCI") ? active : inactive));
        bostanciButton.setTextColor(selectedStation.equals("BOSTANCI") ? 0xFFFFFFFF : 0xFF344A63);
        sogutButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
            selectedStation.equals("SOGUTLUCESME") ? active : inactive));
        sogutButton.setTextColor(selectedStation.equals("SOGUTLUCESME") ? 0xFFFFFFFF : 0xFF344A63);
    }

    private void loadArrivals() {
        if (arrivalsLoading || trainList == null) return;
        arrivalsLoading = true;
        if (refreshButton != null) refreshButton.setEnabled(false);
        if (feedStatus != null && trainList.getChildCount() == 0) feedStatus.setText("Canlı sefer bilgileri alınıyor…");
        final String station = selectedStation;
        new Thread(() -> {
            HttpURLConnection c = null;
            JSONObject data = null;
            String error = null;
            try {
                URL url = new URL(WORKER + "/api/arrivals?station=" + station);
                c = (HttpURLConnection) url.openConnection();
                c.setRequestMethod("GET");
                c.setConnectTimeout(12000);
                c.setReadTimeout(15000);
                c.setUseCaches(false);
                c.setRequestProperty("Accept", "application/json");
                c.setRequestProperty("Cache-Control", "no-cache");
                int code = c.getResponseCode();
                InputStream stream = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
                String body = read(stream);
                if (code < 200 || code >= 300) throw new Exception("Sunucu HTTP " + code + ": " + body);
                data = new JSONObject(body);
            } catch (Exception e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            } finally {
                if (c != null) c.disconnect();
            }
            final JSONObject result = data;
            final String failure = error;
            runOnUiThread(() -> {
                arrivalsLoading = false;
                if (refreshButton != null) refreshButton.setEnabled(true);
                if (!station.equals(selectedStation)) return;
                if (failure != null) {
                    if (feedStatus != null) feedStatus.setText("Canlı veri alınamadı: " + failure);
                    summary.setText("Sunucuya bağlanılamadı");
                    if (trainList.getChildCount() == 0) showMessage("Bağlantı kurulamadı. Yenile düğmesine dokun.");
                } else {
                    renderArrivals(result);
                }
            });
        }).start();
    }

    private void renderArrivals(JSONObject data) {
        JSONArray records = data.optJSONArray("records");
        if (records == null) records = new JSONArray();
        int live = 0, delayed = 0, unavailable = 0;
        for (int i = 0; i < records.length(); i++) {
            JSONObject r = records.optJSONObject(i);
            if (r == null) continue;
            String state = r.optString("status", "NO_DATA");
            if ("LIVE".equals(state)) {
                live++;
                if (r.optInt("delayMinutes", 0) > 0) delayed++;
            } else unavailable++;
        }

        String stationName = "BOSTANCI".equals(selectedStation) ? "Bostancı" : "Söğütlüçeşme";
        String checked = formatIso(data.optString("checkedAt", ""));
        String date = data.optString("date", "");
        feedStatus.setText("Son sunucu kontrolü: " + (checked.isEmpty() ? "henüz yok" : checked)
            + (date.isEmpty() ? "" : "  ·  " + date));
        summary.setText(stationName + "  ·  " + records.length() + " sefer  ·  "
            + live + " canlı  ·  " + delayed + " rötarlı"
            + (unavailable > 0 ? "  ·  " + unavailable + " canlı veri bekliyor" : ""));

        trainList.removeAllViews();
        if (records.length() == 0) {
            showMessage("Bu istasyon için bugün listelenecek sefer bulunamadı.");
            return;
        }

        for (int i = 0; i < records.length(); i++) {
            JSONObject r = records.optJSONObject(i);
            if (r == null) continue;
            trainList.addView(trainCard(r));
        }

        String sourceError = data.optString("sourceError", "");
        if (!sourceError.isEmpty() && !"null".equals(sourceError)) {
            TextView warning = text("TCDD kaynak uyarısı: " + sourceError, 11, 0xFF9A5C22, false);
            warning.setPadding(dp(10), dp(8), dp(10), dp(8));
            trainList.addView(warning);
        }
    }

    private View trainCard(JSONObject r) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackground(cardBackground(0xFFFFFFFF, 0xFFDDE4ED));
        LinearLayout.LayoutParams cardLp = params(-1, -2);
        cardLp.bottomMargin = dp(10);
        card.setLayoutParams(cardLp);

        String number = r.optString("trainNo", "—");
        String state = r.optString("status", "NO_DATA");
        int delay = r.optInt("delayMinutes", 0);
        String stateText;
        int stateColor;
        if ("LIVE".equals(state)) {
            if (delay > 0) {
                stateText = "+" + delay + " DK RÖTAR";
                stateColor = 0xFFB34D32;
            } else if (delay < 0) {
                stateText = Math.abs(delay) + " DK ERKEN";
                stateColor = 0xFF287A5A;
            } else {
                stateText = "ZAMANINDA";
                stateColor = 0xFF287A5A;
            }
        } else {
            stateText = "CANLI VERİ YOK";
            stateColor = 0xFF78879A;
        }

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView train = text("YHT " + number, 18, 0xFF17283D, true);
        top.addView(train, new LinearLayout.LayoutParams(0, -2, 1));
        TextView badge = text(stateText, 10, stateColor, true);
        badge.setGravity(Gravity.CENTER);
        badge.setPadding(dp(8), dp(6), dp(8), dp(6));
        badge.setBackground(cardBackground(0xFFF1F4F8, 0xFFE0E6EE));
        top.addView(badge);
        card.addView(top);

        String origin = r.optString("origin", "—");
        String destination = r.optString("destination", "—");
        TextView route = text(origin + "  →  " + destination, 12, 0xFF718096, false);
        route.setPadding(0, dp(3), 0, dp(10));
        card.addView(route);

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.HORIZONTAL);
        details.addView(detailBlock("TARİFELİ VARIŞ", r.optString("scheduledArrival", "—")), new LinearLayout.LayoutParams(0, -2, 1));
        String expected = r.optString("expectedArrival", "");
        if (expected.isEmpty() || "null".equals(expected)) expected = "Canlı veri bekleniyor";
        details.addView(detailBlock("BEKLENEN VARIŞ", expected), new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(details);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(0, dp(8), 0, 0);
        String delayText = "LIVE".equals(state) ? (delay > 0 ? "+" + delay + " dakika" : delay < 0 ? delay + " dakika" : "0 dakika · zamanında") : "—";
        TextView delayView = text("Rötar: " + delayText, 12, stateColor, true);
        bottom.addView(delayView, new LinearLayout.LayoutParams(0, -2, 1));
        TextView updated = text("Güncelleme " + formatIso(r.optString("updatedAt", "")), 10, 0xFF8A96A5, false);
        bottom.addView(updated);
        card.addView(bottom);
        return card;
    }

    private View detailBlock(String label, String value) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(dp(9), dp(8), dp(7), dp(8));
        block.setBackground(cardBackground(0xFFF4F6F9, 0xFFE8EDF3));
        TextView l = text(label, 9, 0xFF8793A2, true);
        TextView v = text(value, value.length() > 14 ? 12 : 18, 0xFF20364F, true);
        v.setPadding(0, dp(5), 0, 0);
        block.addView(l);
        block.addView(v);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) block.getLayoutParams();
        return block;
    }

    private void showMessage(String message) {
        if (trainList == null) return;
        trainList.removeAllViews();
        TextView empty = text(message, 13, 0xFF708096, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(18), dp(24), dp(18), dp(24));
        empty.setBackground(cardBackground(0xFFFFFFFF, 0xFFDDE4ED));
        trainList.addView(empty, params(-1, -2));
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
            + (saved.isEmpty() ? "\nHenüz veri gönderilmedi." : "\n" + saved));
    }

    private void checkServer() {
        serverButton.setEnabled(false);
        serverButton.setText("SUNUCU KONTROL EDİLİYOR…");
        new Thread(() -> {
            String result;
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(WORKER + "/api/health").openConnection();
                c.setConnectTimeout(12000);
                c.setReadTimeout(12000);
                c.setRequestProperty("Accept", "application/json");
                int code = c.getResponseCode();
                InputStream stream = code >= 200 && code < 300 ? c.getInputStream() : c.getErrorStream();
                String body = read(stream);
                if (code < 200 || code >= 300) throw new Exception("HTTP " + code + ": " + body);
                JSONObject j = new JSONObject(body);
                StringBuilder b = new StringBuilder("SUNUCU: ");
                b.append(j.optBoolean("ok") ? "ÇALIŞIYOR" : "SORUN VAR");
                b.append("\nKaynak: ").append(j.optString("source", "—"));
                b.append("\nSon kontrol: ").append(formatIso(j.optString("lastCheck", "")));
                b.append("\nSon başarılı veri: ").append(formatIso(j.optString("lastSuccessAt", "")));
                b.append("\nEşleşen sefer: ").append(j.optInt("matchedRecordCount", 0));
                b.append("\nCanlı kayıt: ").append(j.optInt("liveRecordCount", 0));
                result = b.toString();
            } catch (Exception e) {
                result = "Sunucu kontrolü başarısız: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            } finally {
                if (c != null) c.disconnect();
            }
            final String message = result;
            runOnUiThread(() -> {
                RelayConfig.setStatus(this, message);
                updateStatus();
                serverButton.setEnabled(true);
                serverButton.setText("SUNUCU DURUMUNU KONTROL ET");
            });
        }).start();
    }

    private String read(InputStream stream) throws Exception {
        if (stream == null) return "";
        try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        }
    }

    private String formatIso(String value) {
        if (value == null || value.isEmpty() || "null".equals(value)) return "—";
        try {
            String fixed = value;
            if (fixed.endsWith("Z")) fixed = fixed.substring(0, fixed.length() - 1);
            java.time.LocalDateTime utc = java.time.LocalDateTime.parse(value.endsWith("Z") ? value.substring(0, value.length()-1) : value);
            java.time.ZonedDateTime zoned = utc.atZone(TimeZone.getTimeZone("UTC").toZoneId())
                .withZoneSameInstant(TimeZone.getDefault().toZoneId());
            return String.format(Locale.forLanguageTag("tr-TR"), "%02d:%02d", zoned.getHour(), zoned.getMinute());
        } catch (Exception ignored) {
            try {
                SimpleDateFormat input = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
                input.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date d = input.parse(value);
                if (d == null) return value;
                SimpleDateFormat output = new SimpleDateFormat("HH:mm", new Locale("tr", "TR"));
                return output.format(d);
            } catch (Exception e) {
                return value;
            }
        }
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(size);
        v.setTextColor(color);
        if (bold) v.setTypeface(null, Typeface.BOLD);
        return v;
    }

    private GradientDrawable cardBackground(int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(14));
        d.setStroke(dp(1), stroke);
        return d;
    }

    private LinearLayout.LayoutParams params(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override protected void onResume() {
        super.onResume();
        updateStatus();
        uiHandler.removeCallbacks(statusRefresh);
        uiHandler.removeCallbacks(arrivalRefresh);
        uiHandler.post(statusRefresh);
        uiHandler.post(arrivalRefresh);
    }

    @Override protected void onPause() {
        uiHandler.removeCallbacks(statusRefresh);
        uiHandler.removeCallbacks(arrivalRefresh);
        super.onPause();
    }
}
