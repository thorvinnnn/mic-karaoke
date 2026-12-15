# Karaoke WiFi v1.0

Dua HP Android: **HP Mic** (rekam + efek) mengirim suara lewat WiFi ke **HP Player**
(kamu putar lagu dari YouTube sendiri; suara mic dicampur oleh Android, lalu keluar ke speaker lewat kabel/Bluetooth).

## Fitur
- Penemuan HP Player otomatis di WiFi yang sama (NSD), plus input IP manual
- Efek: Noise Gate, Auto Tune (beta), Pitch/Voice Changer, Robot, Equalizer 3 band, Echo, Reverb
- 8 preset: Natural, Studio, Konser, Gema, Auto Tune, Anak kecil, Raksasa, Robot
- Indikator koneksi: latensi jaringan, paket hilang, level suara
- Mode latensi di Player: Cepat / Seimbang / Stabil
- Tombol Bisukan dan Berhenti di notifikasi; pengaturan tersimpan otomatis

## Mendapatkan APK (tanpa PC)
1. Tab **Actions → Build APK → Run workflow** (atau otomatis setelah push ke `main`).
2. Unduh artifact **karaoke-apk**, ekstrak, install `app-release.apk`.

## Catatan
- Pakai kabel untuk HP Player ke speaker; Bluetooth menambah 150-300 ms.
- Auto Tune bekerja terbaik dengan earphone (tanpa suara speaker masuk ke mic).
- Keystore di repo hanya untuk pemakaian pribadi. Untuk Play Store buat keystore rahasia sendiri.
