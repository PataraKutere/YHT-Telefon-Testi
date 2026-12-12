# İstanbul YHT Takip — Android

Telefon, TCDD'nin canlı servisinden doğrudan veri alır ve kimlik doğrulamalı aktarım bağlantısıyla Cloudflare Worker'a gönderir.

## Sürüm 1.2
- Uygulama açıkken aktarım durumu otomatik yenilenir.
- Sunucu sağlık durumu ve istasyon aktarım sayıları uygulama içinden kontrol edilebilir.
- Canlı takip sitesi uygulamadan açılabilir.

## İstasyonlar
- Bostancı: 1323
- Söğütlüçeşme: 1325

## Android kullanımı
1. APK'yı telefona kur.
2. Uygulamayı açıp verilen aktarım anahtarını ilk kurulum alanına yapıştır ve ANAHTARI GÜVENLİ KAYDET düğmesine bas.
3. CANLI TAKİBİ BAŞLAT düğmesine bas.
4. Bildirim alanında İstanbul YHT canlı takip bildirimi açık kalmalı. Uygulama yaklaşık 2 dakikada bir iki istasyonu sorgular ve sunucuya aktarır.
5. Takibi bitirmek için uygulamadan veya kalıcı bildirimdeki Durdur seçeneğinden durdur.

Aktarım anahtarı Android Keystore ile şifrelenerek cihazda saklanır. Anahtar uygulama kaynak koduna gömülü değildir.

## Teknik
- TCDD channel-token ve train-status servislerine doğrudan Android telefondan istek atılır.
- Ham JSON yanıtları HTTPS üzerinden /api/relay adresine gönderilir.
- Worker, relay anahtarını kontrol eder, hedef seferleri çıkarır, canlı verileri KV'ye ve değişen varış/rötar bilgilerini geçmişe yazar.
- Android'deki foreground service kalıcı bildirim gösterir. Android üreticisinin pil tasarrufu ayarları arka plan çalışmasını etkileyebilir.
