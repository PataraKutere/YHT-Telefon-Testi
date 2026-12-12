# İstanbul YHT Takip — Android

Telefon, TCDD'nin canlı servisinden doğrudan veri alır ve kimlik doğrulamalı aktarım bağlantısıyla Cloudflare Worker'a gönderir. Uygulama aynı zamanda sunucudaki güncel gelen seferleri ekranda gösterir.

## Sürüm 1.3
- Söğütlüçeşme ve Bostancı arasında istasyon seçimi.
- Her sefer için tren numarası, güzergâh, tarifeli varış, TCDD beklenen varış ve rötar/erken varış bilgisi.
- Son canlı veri saati, canlı kayıt ve rötarlı sefer özeti.
- Sefer ekranı 20 saniyede bir sunucudan yenilenir; TCDD telefon aktarımı yaklaşık 2 dakikada bir sürer.
- Aktarım ve sunucu kontrol araçları uygulamada korunur.

## İstasyonlar
- Bostancı: 1323
- Söğütlüçeşme: 1325

## Android kullanımı
1. APK'yı telefona kur.
2. Uygulamayı açıp verilen aktarım anahtarını ilk kurulum alanına yapıştır ve ANAHTARI KAYDET düğmesine bas.
3. CANLI AKTARIMI BAŞLAT düğmesine bas.
4. Gelen trenler ekranında istasyon seç; liste kendiliğinden yenilenir. TCDD'de canlı kayıt yoksa beklenen varış ve rötar uydurulmaz, veri bekleniyor olarak görünür.
5. Bildirim alanında İstanbul YHT canlı takip bildirimi açık kalmalı. Takibi bitirmek için uygulamadan veya kalıcı bildirimdeki Durdur seçeneğinden durdur.

Aktarım anahtarı Android Keystore ile şifrelenerek cihazda saklanır. Anahtar uygulama kaynak koduna gömülü değildir.

## Teknik
- TCDD channel-token ve train-status servislerine doğrudan Android telefondan istek atılır.
- Ham JSON yanıtları HTTPS üzerinden /api/relay adresine gönderilir.
- Worker, relay anahtarını kontrol eder, hedef seferleri çıkarır, canlı verileri KV'ye ve değişen varış/rötar bilgilerini geçmişe yazar.
- Android'deki foreground service kalıcı bildirim gösterir. Android üreticisinin pil tasarrufu ayarları arka plan çalışmasını etkileyebilir.
