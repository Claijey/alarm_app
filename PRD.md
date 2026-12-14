## 6. UI/UX Tasarım Anayasası (Anti-AI-Slop Kuralları)

Arayüzü sıradan bir dashboard gibi değil; **Oura**, **Apple Sleep**, **Rise Science** ve **Braun/Nothing** saatlerinden ilham alan, sakin, dokunsal ve gece göz yormayan bir başucu enstrümanı gibi tasarla.

### Renk Paleti (Sirkadiyen & Sıcak Karanlık Mod)
- **Ana Arka Plan:** `#0D0E11` (Zifiri siyah değil, derin sıcak obsidyen)
- **İkincil Yüzey (Kartlar):** `#16181D` (1dp çok ince `#23262E` kenarlık, gölge yok)
- **Birincil Metin:** `#F4F1EA` (Kör edici saf beyaz yerine sıcak kırık beyaz)
- **İkincil Metin:** `#8E929B`
- **Vurgu Rengi (Şafak / Aktif Alarm):** `#F5A65B` (Sıcak kehribar) ve yumuşak geçiş `#E87A3E`
- **Gece / Uyku Vurgusu:** `#6B7FA3` (Sakin gece mavisi — asla parlak neon değil)

### Tipografi ve Boşluk Kuralları
- **Saat Gösterimleri:** Çok büyük (`56sp–72sp`), ince/orta ağırlıkta, mutlaka `fontFeatureSettings = "tnum"` (tabular numerals) kullanarak rakamların titremesini engelle.
- **Font:** Başlık ve saatlerde geometrik/temiz sans-serif (`Plus Jakarta Sans` veya `Inter` / `DM Sans`); teknik etiketlerde hafif geniş harf aralıklı (`letterSpacing = 0.08em`) küçük büyük harfler (`11sp–12sp`).
- **Boşluk:** 8dp grid sistemi kullan. Ekran kenar boşlukları en az `20dp–24dp`, bölümler arası boşluk `28dp–32dp` olsun. Sıkışık düzen kurma.

### Özel Etkileşimler (Uygulamaya Karakter Katan Detaylar)
- **Dairesel Uyku Yayı (Apple Sleep tarzı):** Alarm kurma ekranında klasik liste seçici yerine, başlangıç (ay ikonu) ve bitiş (güneş ikonu) noktaları parmakla sürüklenebilen, 90 dakikalık döngü noktalarını ince çentiklerle gösteren dairesel bir saat yayı oluştur. Sürüklerken hafif haptik titreşim (`HapticFeedbackType.TextHandleMove`) ver.
- **Atmosferik Üst Alan:** Ana ekranın üstünde, günün saatine göre çok hafif renk değiştiren (gece derin lacivert, sabaha yakın kehribar) sade bir ortam ışığı (ambient glow) olsun.

### Kesin Yasaklar (Bunları ASLA Yapma)
- ASLA mor/pembe/turkuaz "AI neon gradyanları" kullanma.
- ASLA UI içinde emoji (⏰, 🌙, 🔥, ✅ vb.) kullanma; yalnızca ince çizgili (1.5dp stroke) tutarlı vektör ikonlar (Material Symbols Rounded / Lucide tarzı) kullan.
- ASLA kart içine kart koyma ve ağır `elevation` gölgeleri basma.
- ASLA tek ekrana 3'ten fazla grafik veya karmaşık ayar yığma; ikincil ayarları alt çekmeceye (Modal Bottom Sheet) gizle.
