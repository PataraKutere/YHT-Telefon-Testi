package com.patara.yhttest;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.*;
import android.view.ViewGroup;
import org.json.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TextView output;
    private Button testButton;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 36, 28, 24);
        root.setBackgroundColor(0xFFF4F6F8);

        TextView title = new TextView(this);
        title.setText("YHT TELEFON TESTİ");
        title.setTextSize(23);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(0xFF17212B);
        root.addView(title);

        TextView info = new TextView(this);
        info.setText("Telefonunun TCDD canlı tren verisi servisine doğrudan erişip erişemediğini kontrol eder. Bostancı (1323) ve Söğütlüçeşme (1325) sorgulanır.");
        info.setTextSize(15);
        info.setTextColor(0xFF344454);
        info.setPadding(0, 16, 0, 20);
        root.addView(info);

        testButton = new Button(this);
        testButton.setText("TCDD CANLI BAĞLANTISINI TEST ET");
        root.addView(testButton, new LinearLayout.LayoutParams(-1, -2));

        output = new TextView(this);
        output.setText("Henüz test yapılmadı.");
        output.setTextSize(13);
        output.setTextColor(0xFF17212B);
        output.setTextIsSelectable(true);
        output.setPadding(0, 22, 0, 0);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(output);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, 0, 1);
        sp.topMargin = 12;
        root.addView(scroll, sp);
        setContentView(root);

        testButton.setOnClickListener(v -> runTest());
    }

    private void runTest() {
        testButton.setEnabled(false);
        output.setText("TCDD sunucusuna bağlanılıyor...\n");
        executor.execute(() -> {
            StringBuilder report = new StringBuilder();
            try {
                String tokenBody = request("https://web-api-prod-ytp.tcddtasimacilik.gov.tr/tms/channel-token", null);
                JSONObject tokenJson = new JSONObject(tokenBody);
                String token = findToken(tokenJson);
                if (token == null || token.isEmpty()) throw new Exception("Token yanıtında erişim anahtarı bulunamadı. Yanıt: " + tokenBody);
                report.append("TOKEN: BAŞARILI\n\n");
                queryStation(report, "BOSTANCI", "1323", token);
                queryStation(report, "SÖĞÜTLÜÇEŞME", "1325", token);
            } catch (Exception e) {
                report.append("BAĞLANTI HATASI\n").append(e.getMessage());
            }
            final String result = report.toString();
            runOnUiThread(() -> {
                output.setText(result);
                testButton.setEnabled(true);
            });
        });
    }

    private void queryStation(StringBuilder report, String name, String id, String token) {
        report.append("===== ").append(name).append(" (").append(id).append(") =====\n");
        try {
            String url = "https://web-api-prod-ytp.tcddtasimacilik.gov.tr/pex/pex/train-status?stationId=" + id + "&type=gelen";
            String body = request(url, token);
            report.append("HTTP 200 / YANIT ALINDI\n").append(pretty(body)).append("\n\n");
        } catch (Exception e) {
            report.append("İSTASYON SORGUSU HATASI: ").append(e.getMessage()).append("\n\n");
        }
    }

    private String request(String address, String token) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setRequestMethod("GET");
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Accept", "application/json, text/plain, */*");
        c.setRequestProperty("Origin", "https://ebilet.tcddtasimacilik.gov.tr");
        c.setRequestProperty("Referer", "https://ebilet.tcddtasimacilik.gov.tr/");
        c.setRequestProperty("unit-id", "3895");
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36");
        if (token != null) c.setRequestProperty("Authorization", "Bearer " + token);
        int code = c.getResponseCode();
        InputStream is = code >= 200 && code < 400 ? c.getInputStream() : c.getErrorStream();
        String body = read(is);
        c.disconnect();
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code + ": " + body);
        return body;
    }

    private String read(InputStream is) throws Exception {
        if (is == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[4096]; int n;
        while ((n = is.read(b)) != -1) out.write(b, 0, n);
        is.close();
        return out.toString("UTF-8");
    }

    private String findToken(JSONObject o) {
        String[] keys = {"token", "accessToken", "channelToken", "access_token"};
        for (String k : keys) if (o.has(k) && !o.isNull(k)) return o.optString(k, null);
        JSONObject d = o.optJSONObject("data");
        if (d != null) for (String k : keys) if (d.has(k) && !d.isNull(k)) return d.optString(k, null);
        return null;
    }

    private String pretty(String raw) {
        try { return new JSONArray(raw).toString(2); }
        catch (Exception ignored) {
            try { return new JSONObject(raw).toString(2); }
            catch (Exception ignoredAgain) { return raw; }
        }
    }

    @Override protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
