# Mushafku

Aplikasi Android offline-first (`id.mushafku`) untuk membaca Al-Qur'an, memutar dan mengunduh murottal per surat, jadwal sholat otomatis berbasis lokasi dengan alarm adzan lengkap, serta kompas arah kiblat.

## Fitur v0.3.0

- **Al-Qur'an offline penuh:** 114 surat (6.236 ayat) berisi teks Arab, transliterasi Latin, terjemahan Bahasa Indonesia, dan tafsir Kemenag RI di-bundle langsung di `assets/quran/` dengan verifikasi `SHA256SUMS.txt`. Pilihan ukuran huruf (Kecil, Normal, Besar, Ekstra) dengan pratinjau langsung.
- **Kutipan ayat & hadits harian:** 17 kutipan terverifikasi di `assets/daily_quotes.json` (10 ayat Kemenag RI + 7 kutipan matan HR. Bukhari) yang berganti tiap hari secara offline.
- **Murottal full surat atau per ayat:** 6 pilihan qari resmi EQuran.id (`01`–`06`), bisa diputar online atau diunduh offline baik **full surat** (`audioFull`) maupun **per ayat** (`audio-partial`, satu per satu atau unduh semua ayat sekaligus dengan tombol batalkan). Penyimpanan lokal memakai penulisan atomik (`.part` → `.mp3`) di `noBackupFilesDir`, pemutaran background via `Media3`.
- **Jadwal sholat offline & widget layar utama:** dihitung lokal dengan `adhan2` (MIT) memakai parameter Kemenag RI (Subuh 20°, Isya 18°, Ashar Syafi'i, ihtiyat) dari koordinat GPS atau pilihan manual 42 kota Indonesia (`assets/cities.json`), lengkap dengan widget layar utama `PrayerWidgetProvider` (mode terang/gelap).
- **Setup wizard instalasi pertama:** 4 langkah (tema/Monet & jalur update, lokasi & pratinjau jadwal, izin notifikasi, alarm presisi & baterai latar belakang, serta uji suara adzan & Al-Fatihah).
- **Alarm adzan & pengingat per waktu:** setiap waktu sholat punya pilihan **Mati**, **Notif saja** (notifikasi biasa tanpa adzan), atau **Adzan** (alarm adzan lengkap via `AdzanService`, jeda murottal bila aktif, tombol **Hentikan**, auto-stop saat selesai), dilengkapi izin baterai latar belakang (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) dan pilihan **4 muazin** (`Nasser al Qatami` bawaan offline + 3 unduh on-demand dari Archive.org) serta **2 pilihan adzan Subuh** (`Misyari Rasyid Al-Afasi` bawaan offline atau ikuti muazin biasa).
- **Arah kiblat digital offline:** penunjuk arah kiri/kanan + derajat + bar tengah + haptic saat sejajar, memakai `Sensor.TYPE_ROTATION_VECTOR` + koreksi deklinasi `GeomagneticField` dan fallback statis.
- **Simpan & Setelan terpisah:** tab **Simpan** khusus bookmark & penyimpanan audio offline; tab **Setelan** diklasifikasikan ke 5 menu (**Tampilan**, **Qari & Muazin**, **Notifikasi & Izin**, **Uji Suara**, **Pembaruan & Tentang**) dengan daftar lengkap **6 qari** terlihat langsung.
- **Desain minimalis (`antislop-ui`):** pill bar navigasi benar-benar mengambang di atas konten, tema adaptif Monet/Material You (Android 12+) dengan fallback palet terang/gelap WCAG AA di [DESIGN.md](DESIGN.md), dan 1 set ikon outline monoline kustom.

## Versi & Build CI

- Versi otomatis: `0.3.0-ci.<commitCount>.<shortSha>` (bisa di-override lewat input `version_name` di workflow).
- Build dijalankan manual lewat GitHub Actions (`Build Mushafku APK`, `workflow_dispatch`) dengan opsi `release-signed`, `minified-preview`, atau `debug`, serta `publish_release` (default `true`) yang mengunggah `Mushafku-v<ver>.apk` + `SHA256SUMS.txt` ke GitHub Releases (`--prerelease` otomatis untuk tag `-ci.`). Tidak ada auto-build saat push.
- Keystore release disimpan di luar repository (backup wajib disimpan aman oleh pemilik). Secrets yang digunakan workflow:
  - `ANDROID_KEYSTORE_BASE64`
  - `ANDROID_KEYSTORE_PASSWORD`
  - `KEY_ALIAS`
  - `KEY_PASSWORD`

## Batasan yang Diketahui

- Android 12+ memerlukan izin **Alarm & pengingat** (`SCHEDULE_EXACT_ALARM`) agar adzan berbunyi tepat menit; jika ditolak, aplikasi fallback ke alarm tidak presisi (`setAndAllowWhileIdle`).
- Android 14+ membatasi *full-screen intent* untuk aplikasi di luar jam/telepon; tombol **Hentikan** di notifikasi prioritas tinggi tetap berjalan tanpa izin khusus.
- Font Arab memakai `Amiri` (SIL OFL 1.1) karena halaman unduhan `lajnah.kemenag.go.id` tidak menyediakan tautan langsung `.ttf` untuk skrip otomatis; dapat diganti ke `LPMQ Isep Misbah` secara manual kapan saja.
- Daftar pilihan kota manual saat ini berisi 42 kota utama/ibu kota provinsi Indonesia (`assets/cities.json`); GPS tetap menghitung koordinat di mana pun di dunia.

## Lisensi & Atribusi Sumber

- **Kode sumber aplikasi:** [GNU General Public License v3.0 (GPL-3.0)](LICENSE). Teks Al-Qur'an, terjemahan, tafsir, font, dan audio mengikuti ketentuan masing-masing sumber di bawah ini.
- **Teks Al-Qur'an, transliterasi, terjemahan, tafsir, & CDN audio murottal:** Kementerian Agama Republik Indonesia melalui [EQuran.id API v2](https://equran.id) (data dipertahankan apa adanya tanpa modifikasi teks).
  - `01` Abdullah Al-Juhany
  - `02` Abdul Muhsin Al-Qasim
  - `03` Abdurrahman as-Sudais
  - `04` Ibrahim Al-Dossari
  - `05` Misyari Rasyid Al-Afasi
  - `06` Yasser Al-Dosari
- **Audio adzan (`res/raw/`):** [Adhan Notifications — Archive.org](https://archive.org/details/adhan.notifications) (berlabel `Public Domain Mark 1.0` pada metadata Archive.org; ganti dengan rekaman CC0 langsung dari perekam jika ingin distribusi komersial/luas bebas risiko klaim hak cipta):
  - `adzan_regular.mp3`: `Nasser_al_Qatami_Adhan.mp3`
  - `adzan_fajr.mp3`: `Mishary_Rashid_al_Afasy_Fajr_Adhan.mp3`
- **Font Arab:** [Amiri Regular](https://github.com/google/fonts/tree/main/ofl/amiri) (SIL Open Font License 1.1; teks lisensi lengkap di [AMIRI-OFL.txt](app/src/main/assets/licenses/AMIRI-OFL.txt)).
- **Hadits harian:** kutipan matan HR. Bukhari dari [fawazahmed0/hadith-api](https://github.com/fawazahmed0/hadith-api) (`ind-bukhari`); ayat harian diambil langsung dari snapshot Kemenag RI lokal.
- **Perhitungan jadwal sholat & arah kiblat:** [`com.batoulapps.adhan:adhan2`](https://github.com/batoulapps/adhan-kotlin) (MIT License).
