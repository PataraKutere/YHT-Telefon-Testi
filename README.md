# YHT Telefon Testi

Android uygulaması, telefondan TCDD'nin canlı tren servisine doğrudan erişimi test eder.

- Bostancı istasyon kodu: 1323
- Söğütlüçeşme istasyon kodu: 1325
- Uygulama verileri başka bir sunucuya yüklemez.
- Test, TCDD'nin erişim politikalarına tabidir; HTTP 403/IP_BLOCKED dönerse uygulama bunu ekranda gösterir.

## APK indirme
GitHub Actions içindeki **Android APK Build** çalışmasının **YHT-Telefon-Testi-APK** artifact'ini indirip ZIP içindeki APK'yı telefona kurun.
