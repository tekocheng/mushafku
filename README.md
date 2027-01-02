# Mushafku

**Al-Qur'an offline, jadwal sholat, Imsakiyah Ramadhan, dan kiblat digital dalam satu aplikasi Android ringan.**

Gratis · Tanpa iklan · Tanpa pelacak · [GPL-3.0](LICENSE) · Android 8.0+ (`minSdk 26`, `targetSdk 37`) · Pengembang: Muhammad Rezky.

## Unduh

Ambil APK terbaru (`Mushafku-v*.apk`) dan checksum `SHA256SUMS.txt` di [GitHub Releases](https://github.com/tekocheng/mushafku/releases).

## Fitur (`v0.8.4`)

- **Al-Qur'an offline:** 114 surat (6.236 ayat) dan indeks 30 Juz (Mushaf Standar Indonesia / Kemenag RI) berisi teks Arab, transliterasi Latin, terjemahan Indonesia, tafsir Kemenag RI, bookmark, penanda terakhir dibaca, 4 ukuran huruf (`Kecil` s.d. `Ekstra`), toggle Latin/terjemahan, layar tetap menyala saat membaca, navigasi surat sebelumnya/berikutnya, salin/bagikan ayat, lompat ke nomor ayat, pencarian Arab/Latin/terjemahan (ter-cache malas di memori), serta **Mode Full** (tampilan mushaf Arab penuh dengan ketuk ayat untuk putar/bookmark/tafsir/bagikan dan tombol cepat ukuran huruf).
- **Kutipan harian:** 17 kutipan berbahasa Indonesia (10 ayat Kemenag RI + 7 matan HR. Bukhari). Ketuk kartu untuk membaca teks lengkap.
- **Murottal (6 qari):** streaming atau unduh offline per surat maupun per ayat (dengan unduh massal, tombol batal, mini-player global, dan mode putar **Sekali** / **Ulang Ayat** / **Ulang Surat** / **Lanjut**). Pemutaran surat memakai playlist Media3 per ayat agar highlight dan auto-scroll tetap akurat di mode kartu maupun **Mode Full** (butuh unduhan per ayat untuk offline). Unduhan bertahan saat layar diputar lewat `AppRuntime`. Penulisan file bersifat atomik (`.part` ke `.mp3`) di `noBackupFilesDir`.
- **Jadwal sholat & widget:** perhitungan offline Kemenag RI memakai `adhan2` dari GPS atau 514 kabupaten/kota di 38 provinsi Indonesia, koreksi menit ihtiyat (`-10` s.d. `+10`), pengingat Imsak, dan widget layar utama terang/gelap.
- **Ramadhan, Imsakiyah & Kalender Muslim:** jadwal Imsakiyah 29/30 hari Ramadhan (kolom `Imsak`, `Subuh`, dan `Maghrib` tampil tanpa geser) serta 11 hari besar Islam memakai `HijrahDate` (Umm al-Qura) bawaan Android.
- **Alarm adzan per waktu:** pilih **Mati**, **Notif saja**, **Notif adzan** (suara adzan bawaan lewat `NotificationChannel` tanpa alarm, berhenti saat digeser), atau **Alarm adzan** (alarm penuh menembus mode hening). Tersedia 4 muazin reguler (Nasser al Qatami bawaan offline + 3 unduhan Archive.org) dan 2 opsi adzan Subuh (Misyari Rasyid Al-Afasi bawaan offline atau ikuti muazin reguler).
- **Kiblat digital:** panduan `Putar ke kiri`, `Putar ke kanan`, atau `Lurus ke kiblat` dalam derajat tabular dengan haptic saat sejajar dan koreksi deklinasi magnet.
- **Setup awal, Cadangan & Setelan:** panduan instalasi 4 langkah (tema, lokasi, izin notifikasi/alarm/baterai dengan fallback ke Setelan saat ditolak permanen, dan uji suara adzan/Al-Fatihah). Uji notifikasi dan suara adzan berjalan otomatis saat memilih mode pengingat di setiap waktu sholat. Tab **Simpan** memisahkan bookmark dan file offline; tab **Setelan** membagi pengaturan ke **Tampilan**, **Qari & Muazin**, **Notifikasi & Izin**, **Uji Suara**, dan **Pembaruan & Tentang** (termasuk ekspor/impor JSON untuk bookmark dan setelan).
- **Pembaruan dalam aplikasi:** cek otomatis saat aplikasi dibuka (jeda 15 menit saat resume, minimal 60 detik saat buka ulang aplikasi, cooldown 10 menit saat gagal), notifikasi instan otomatis via topik Google FCM saat GMS + `google-services.json` tersedia (tanpa menu tambahan), dan cadangan cek background OS tiap 6 jam lewat `AlarmManager` (notifikasi sistem tanpa mengulang tag yang sama atau yang sudah di-dismiss), jalur **Stabil** atau **CI**, dengan verifikasi wajib `SHA256SUMS.txt` sebelum membuka installer APK.
- **Antarmuka:** floating pill bar yang mendukung geser antar tab, tema Material You (Android 12+) dengan fallback palet terang/gelap WCAG AA di [DESIGN.md](DESIGN.md), ikon adaptif `<monochrome>`, dan 1 set ikon monoline kustom.

## Build CI

- Skema versi: `0.8.4-ci.<commitCount>.<shortSha>` (bisa di-override lewat input `version_name`).
- GitHub Actions (`Build Mushafku APK`) menjalankan job `verify` (`testDebugUnitTest` + `lintDebug`) otomatis saat push ke `main` dan pada pull request. Build APK rilis dan publikasi GitHub Releases hanya berjalan manual lewat `workflow_dispatch`.
- Pilihan `build_mode`: `release-signed` (default), `minified-preview`, atau `debug`. Workflow menjalankan `testDebugUnitTest`, `assembleRelease` (atau `assembleDebug` saat `build_mode=debug`), dan `lintDebug` (error blocking), lalu mengunggah APK dan `SHA256SUMS.txt` ke GitHub Releases saat `publish_release=true`.
- Build lokal dari arsip sumber (tanpa `.git`/wrapper) memakai Gradle `9.9.4` dan JDK `21`; tanpa `.git`, `versionCode` default kembali ke `1` kecuali `APP_VERSION_CODE` diset.
- Secret signing yang diperlukan: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `KEY_ALIAS`, dan `KEY_PASSWORD`. Simpan backup keystore di luar repo. Opsional: `MUSHAFKU_GOOGLE_SERVICES_JSON_BASE64` untuk mengaktifkan notifikasi update instan via Google FCM pada build rilis.

## Batasan

- Tanggal Hijriah memakai kalender Umm al-Qura offline; penetapan awal Ramadhan, Idul Fitri, dan Idul Adha di Indonesia mengikuti sidang isbat Kemenag RI (dapat berbeda ±1 hari).
- Android 12 (`API 31–32`) butuh izin **Alarm & pengingat** (`SCHEDULE_EXACT_ALARM`) untuk ketepatan menit; Android 13+ mendeklarasikan `USE_EXACT_ALARM` untuk jadwal sholat presisi. Tanpa izin alarm presisi, sistem memakai alarm tidak presisi (`setAndAllowWhileIdle`); mode **Alarm adzan** memakai `setAlarmClock`.
- Mode **Notif adzan** memakai suara bawaan offline (`R.raw.adzan_regular` / `R.raw.adzan_fajr`) di `NotificationChannel` sehingga mengikuti volume notifikasi/DND dan bisa dipotong pada sebagian OEM; muazin unduhan hanya dipakai pada mode **Alarm adzan**.
- Android 14+ membatasi *full-screen intent* untuk alarm di luar aplikasi jam/telepon; notifikasi prioritas tinggi dengan tombol **Hentikan** tetap berjalan.
- Font Arab memakai `Amiri` (SIL OFL 1.1) karena `lajnah.kemenag.go.id` tidak menyediakan tautan `.ttf` langsung.
- Pilihan wilayah manual berisi 514 kabupaten/kota di 38 provinsi Indonesia; GPS bekerja untuk koordinat mana pun.

## Lisensi & Sumber

- **Kode sumber:** [GNU GPL v3.0](LICENSE). Konten pihak ketiga mengikuti lisensi aslinya.
- **Al-Qur'an, terjemahan, tafsir & CDN murottal:** Kemenag RI via [EQuran.id API v2](https://equran.id) (`01` Abdullah Al-Juhany, `02` Abdul Muhsin Al-Qasim, `03` Abdurrahman as-Sudais, `04` Ibrahim Al-Dossari, `05` Misyari Rasyid Al-Afasi, `06` Yasser Al-Dosari).
- **Hadits harian:** kutipan matan HR. Bukhari dari [fawazahmed0/hadith-api](https://github.com/fawazahmed0/hadith-api) (`ind-bukhari`).
- **Rekaman adzan:** [Adhan Notifications — Archive.org](https://archive.org/details/adhan.notifications) (metadata `Public Domain Mark 1.0`). Untuk distribusi komersial luas, pertimbangkan rekaman CC0 langsung dari perekamnya.
  - Bawaan offline: `Nasser_al_Qatami_Adhan.mp3`, `Mishary_Rashid_al_Afasy_Fajr_Adhan.mp3`
  - Unduhan opsional: `Majed_al_Hamathani_Adhan.mp3`, `Ahmed_al_Imadi_Adhan.mp3`, `Mokhtar_Hadj_Slimane_Adhan.mp3`
- **Font Arab:** [Amiri Regular](https://github.com/google/fonts/tree/main/ofl/amiri) (SIL OFL 1.1; teks lisensi di [AMIRI-OFL.txt](app/src/main/assets/licenses/AMIRI-OFL.txt)).
- **Jadwal sholat & kiblat:** [`com.batoulapps.adhan:adhan2`](https://github.com/batoulapps/adhan-kotlin) (MIT).
- **Daftar kabupaten/kota:** [`cahyadsn/wilayah`](https://github.com/cahyadsn/wilayah) (`wilayah_level_1_2.sql`, Kepmendagri No 300.2.2-2138 Tahun 2025, MIT; teks lisensi di [WILAYAH-MIT.txt](app/src/main/assets/licenses/WILAYAH-MIT.txt)).
- **Inspirasi desain navigasi & transisi pembuka:** [KernelSU-Next](https://github.com/KernelSU-Next/KernelSU-Next) (GNU GPL v3.0).
