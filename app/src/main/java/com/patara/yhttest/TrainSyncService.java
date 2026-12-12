package com.patara.yhttest;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.Instant;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TrainSyncService extends Service {
    private static final String CHANNEL_ID = "yht_live_tracking";
    private static final int NOTIFICATION_ID = 8102;
    private static final long INTERVAL_MS = 120000L;
    private static final String TCDD_BASE = "https://web-api-prod-ytp.tcddtasimacilik.gov.tr";
    private static final String WORKER_BASE = "https://istanbul-yht-takip.28berat28.workers.dev";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private boolean busy = false;
    private final Runnable nextRun = this::runSync;

    @Override public void onCreate() {
        super.onCreate();
        createChannel();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP".equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        startAsForeground("Canlı bağlantı hazırlanıyor…");
        handler.removeCallbacks(nextRun);
        runSync();
        return START_STICKY;
    }

    private void startAsForeground(String text) {
        Notification notification = buildNotification(text);
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void runSync() {
        if (busy) {
            handler.postDelayed(nextRun, 15000L);
            return;
        }
        busy = true;
        executor.execute(() -> {
            String status;
            try {
                status = syncBothStations();
            } catch (Exception e) {
                status = "Aktarım hatası: " + safeMessage(e);
            }
            final String finalStatus = status;
            RelayConfig.setStatus(this, finalStatus);
            handler.post(() -> {
                busy = false;
                updateNotification(finalStatus);
                handler.postDelayed(nextRun, INTERVAL_MS);
            });
        });
    }

    private String syncBothStations() throws Exception {
        String secret = RelayConfig.getSecret(this);
        if (secret.isEmpty()) throw new Exception("Aktarım anahtarı bulunamadı. Uygulamada anahtarı kaydet.");
        String tokenBody = request(TCDD_BASE + "/tms/channel-token", null);
        String token = findToken(new JSONObject(tokenBody));
        if (token == null || token.isEmpty()) throw new Exception("TCDD erişim anahtarı alınamadı.");

        StringBuilder report = new StringBuilder("TCDD bağlantısı başarılı.\n");
        int successful = 0;
        String[] names = {"BOSTANCI", "SOGUTLUCESME"};
        String[] ids = {"1323", "1325"};
        for (int i = 0; i < names.length; i++) {
            try {
                String address = TCDD_BASE + "/pex/pex/train-status?stationId=" + ids[i] + "&type=gelen";
                String raw = request(address, token);
                Object payload = new JSONTokener(raw).nextValue();
                if (!(payload instanceof JSONObject) && !(payload instanceof JSONArray)) {
                    throw new Exception("TCDD yanıtı JSON liste/nesne değil.");
                }
                JSONObject packet = new JSONObject();
                packet.put("station", names[i]);
                packet.put("fetchedAt", Instant.now().toString());
                packet.put("payload", payload);
                JSONObject uploaded = new JSONObject(postRelay(packet, secret));
                if (!uploaded.optBoolean("ok", false)) throw new Exception("Sunucu veriyi kabul etmedi.");
                successful++;
                report.append(names[i]).append(": gönderildi (")
                    .append(uploaded.optInt("matchedRecordCount", 0)).append(" eşleşen sefer).\n");
            } catch (Exception e) {
                report.append(names[i]).append(": HATA — ").append(safeMessage(e)).append("\n");
            }
        }
        report.append("Son kontrol: ").append(Instant.now().toString());
        if (successful == 0) throw new Exception(report.toString());
        return report.toString();
    }

    private String request(String address, String token) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setRequestMethod("GET");
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setRequestProperty("Accept", "application/json, text/plain, */*");
        c.setRequestProperty("Origin", "https://ebilet.tcddtasimacilik.gov.tr");
        c.setRequestProperty("Referer", "https://ebilet.tcddtasimacilik.gov.tr/");
        c.setRequestProperty("unit-id", "3895");
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36");
        if (token != null) c.setRequestProperty("Authorization", "Bearer " + token);
        return readResponse(c);
    }

    private String postRelay(JSONObject payload, String secret) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(WORKER_BASE + "/api/relay").openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(25000);
        c.setDoOutput(true);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("Authorization", "Bearer " + secret);
        byte[] bytes = payload.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        c.setFixedLengthStreamingMode(bytes.length);
        try (OutputStream out = c.getOutputStream()) { out.write(bytes); }
        return readResponse(c);
    }

    private String readResponse(HttpURLConnection c) throws Exception {
        try {
            int code = c.getResponseCode();
            InputStream stream = code >= 200 && code < 400 ? c.getInputStream() : c.getErrorStream();
            String body = read(stream);
            if (code < 200 || code >= 300) throw new Exception("HTTP " + code + ": " + body);
            return body;
        } finally {
            c.disconnect();
        }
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

    private String findToken(JSONObject object) {
        String[] keys = {"token", "accessToken", "channelToken", "access_token"};
        for (String key : keys) {
            String value = object.optString(key, "");
            if (!value.isEmpty() && !"null".equals(value)) return value;
        }
        JSONObject data = object.optJSONObject("data");
        if (data != null) {
            for (String key : keys) {
                String value = data.optString(key, "");
                if (!value.isEmpty() && !"null".equals(value)) return value;
            }
        }
        JSONObject result = object.optJSONObject("result");
        if (result != null) {
            for (String key : keys) {
                String value = result.optString(key, "");
                if (!value.isEmpty() && !"null".equals(value)) return value;
            }
        }
        return null;
    }

    private String safeMessage(Exception e) {
        String message = e.getMessage();
        return message == null ? e.getClass().getSimpleName() : message;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "YHT canlı takip", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("TCDD canlı varış bilgilerinin iki dakikada bir aktarılması.");
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String text) {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent content = PendingIntent.getActivity(this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, TrainSyncService.class);
        stop.setAction("STOP");
        PendingIntent stopPending = PendingIntent.getService(this, 1, stop,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        builder.setContentTitle("İstanbul YHT canlı takip")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentIntent(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true);
        builder.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause, "Durdur", stopPending).build());
        return builder.build();
    }

    private void updateNotification(String text) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        manager.notify(NOTIFICATION_ID, buildNotification(text));
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        executor.shutdownNow();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
