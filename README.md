# 🎨 Kreatif Studio — Fotoğraf & Video Editörü

Grafik tasarımcılar ve kreatif foto/video içerik üreticileri için geliştirilmiş,
**170'ten fazla düzenlenebilir efekt ve araç** içeren Android fotoğraf + video
düzenleme uygulaması.

- **161 hazır filtre** — 40 filtre serisi × 4 yoğunluk + Orijinal; aynı filtreler
  hem fotoğrafta hem videoda çalışır
- **25+ profesyonel araç** — renk ayarları, efektler, kırpma/döndürme, metin,
  çizim, çıkartma, kesme, hız…

## 📷 Fotoğraf Editörü

| Kategori | Özellikler |
| --- | --- |
| Filtreler | 161 hazır filtre + yoğunluk ayarı, canlı küçük önizlemeler |
| Ayarla | Parlaklık, pozlama, kontrast, doygunluk, sıcaklık, ton, renk tonu (hue), sepya, negatif, soluklaştırma, kırmızı/yeşil/mavi kanal |
| Efekt | Vinyet, film greni, bulanıklaştırma, netleştirme (unsharp mask) |
| Kırp | Serbest, 1:1, 4:5, 3:4, 16:9, 9:16, 90° döndürme, yatay/dikey çevirme, hassas açı (−45°…45°) |
| Metin | Renk paleti, boyut, sürükleyerek taşıma, iki parmakla büyütme |
| Çiz | Fırça boyutu, 12 renk, son çizimi silme, temizleme |
| Emoji | 48 emoji çıkartma, sürükle & büyüt |

Geri al / yinele desteklenir; dışa aktarma tam çözünürlükte yapılır ve
`Galeri › Pictures › Kreatif Studio` klasörüne kaydedilir.

## 🎬 Video Editörü

- Aynı 161 filtre, oynatıcıda **gerçek zamanlı önizleme** ile (Media3 OpenGL efektleri)
- Renk ayarları: parlaklık, kontrast, doygunluk, sıcaklık, ton, renk tonu, sepya, negatif, RGB kanalları
- Kesme (başlangıç/bitiş noktası), hız 0.25x–4x (ses de uyumlu hızlanır)
- 90° döndürme, yatay/dikey çevirme, en-boy oranı (1:1, 4:5, 16:9, 9:16)
- Ses kapatma
- MP4 olarak `Galeri › Movies › Kreatif Studio` klasörüne dışa aktarma

## 🔧 Teknik

- Kotlin, tamamen programatik arayüz (XML layout yok)
- Fotoğraf hattı: `ColorMatrix` tabanlı filtre motoru + Stack Blur + unsharp mask
- Video hattı: AndroidX **Media3 Transformer** (donanım hızlandırmalı OpenGL efektleri)
- minSdk 24 (Android 7.0), targetSdk 35

## 📦 APK Derleme

GitHub Actions her push'ta imzalı release APK derler ve
[Releases](../../releases) sayfasına `v1.0.0` olarak yükler.

Yerelde derlemek için:

```bash
gradle assembleRelease
# çıktı: app/build/outputs/apk/release/app-release.apk
```

> ⚠️ `signing/release.keystore` yalnızca demo amaçlı bir anahtardır (şifre:
> `kreatifstudio`). Uygulamayı bir mağazada yayınlayacaksanız kendi gizli
> anahtarınızı oluşturun.
