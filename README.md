# 🎨 Kreatif Studio — Fotoğraf & Video Editörü

Grafik tasarımcılar ve kreatif foto/video içerik üreticileri için geliştirilmiş,
**261 filtre & efekt** (161 klasik + 100 artistik — hem fotoğraf hem video),
katmanlar ve maskeleme içeren Android düzenleme stüdyosu.

- **161 klasik filtre** — 40 seri × 4 yoğunluk + Orijinal
- **100 artistik efekt** — ikili ton (duotone), ters duotone, renkli monokrom,
  kanal karıştırma, eşik, X-Ray / termal / gece görüşü, pop-art, asit, grafiti…
- Tüm filtrelerde **yoğunluk kaydırıcısı** ile tam kontrol
- Aynı filtre motoru hem fotoğrafta hem videoda çalışır

## 🏠 Ana Sayfa

- Açılışta **animasyonlu logo** (uygulama içinde çizilen diyafram logosu)
- Ana ekran, **düzenlediğiniz foto ve videoların galerisidir**; bir öğeye
  dokununca doğrudan ilgili editörde açılır
- Yeni düzenleme için fotoğraf/video seçim kartları

## 📷 Fotoğraf Editörü

| Sekme | Özellikler |
| --- | --- |
| Filtreler | 161 klasik filtre + yoğunluk, canlı küçük önizlemeler |
| Artistik | 100 artistik efekt + yoğunluk |
| Ayarla | Parlaklık, pozlama, kontrast, doygunluk, sıcaklık, ton, renk tonu, sepya, negatif, soluklaştırma, RGB kanalları |
| Efekt | Vinyet, film greni, bulanıklaştırma, netleştirme (unsharp mask) |
| Maske | Filtreyi seçili bölgeye uygula: elle **fırça**, **doğrusal** ve **radyal** degrade, ters çevirme, geçiş yumuşaklığı, konum/açı/boyut kontrolleri |
| Katman | Görsel katman ekleme, sürükleme, iki parmakla boyutlandırma, **opaklık**, öne/arkaya alma, gizleme/gösterme, silme; metin/emoji/çizim katman listesi |
| Kırp | Serbest, 1:1, 4:5, 3:4, 16:9, 9:16, 90° döndürme, yatay/dikey çevirme, hassas açı |
| Metin | Renk paleti, boyut, sürükleyerek taşıma, iki parmakla büyütme |
| Çiz | Fırça boyutu, 12 renk, son çizimi silme, temizleme |
| Emoji | 48 emoji çıkartma, sürükle & büyüt |

Sınırsız geri al / yinele; dışa aktarma tam çözünürlükte
`Galeri › Pictures › Kreatif Studio` klasörüne yapılır.

## 🎬 Video Editörü

- 261 filtre (klasik + artistik) **gerçek zamanlı önizleme** ve yoğunluk kontrolüyle
- Renk ayarları: parlaklık, kontrast, doygunluk, sıcaklık, ton, renk tonu, sepya, negatif, RGB
- Kesme (başlangıç/bitiş), hız 0.25x–4x (ses uyumlu), döndürme/çevirme, en-boy oranı
- Ses kapatma; MP4 olarak `Galeri › Movies › Kreatif Studio` klasörüne dışa aktarma

## 🔧 Teknik

- Kotlin, tamamen programatik arayüz (XML layout yok)
- Fotoğraf hattı: `ColorMatrix` filtre motoru + maske kompoziti (PorterDuff) +
  Stack Blur + unsharp mask
- Video hattı: AndroidX **Media3 Transformer** (donanım hızlandırmalı OpenGL efektleri,
  özel `RgbMatrix` ile 261 filtrenin tamamı videoda)
- minSdk 24 (Android 7.0), targetSdk 35

## 📦 APK Derleme

GitHub Actions her push'ta imzalı release APK derler ve
[Releases](../../releases) sayfasına yükler.

Yerelde derlemek için:

```bash
gradle assembleRelease
# çıktı: app/build/outputs/apk/release/app-release.apk
```

> ⚠️ `signing/release.keystore` yalnızca demo amaçlı bir anahtardır (şifre:
> `kreatifstudio`). Uygulamayı bir mağazada yayınlayacaksanız kendi gizli
> anahtarınızı oluşturun.
