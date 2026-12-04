# Shelby+ Launcher

Launcher Android TV dengan fokus pada UI TV dan navigasi remote. Modul baharu
`launcher/` berasingan daripada prototaip kawalan anak lama dalam `app/`.

**Semak UI APK yang berjalan sebelum memilihnya sebagai Home.** Binaan dan ujian
tidak menukar Home, melumpuhkan Google TV, menjalankan debloat atau menyambung
kepada TV pengguna.

| Butiran | Binaan launcher |
|---|---|
| applicationId | dev.shelbyplus.launcher |
| Aktiviti | dev.shelbyplus.launcher.MainActivity |
| Versi | 0.5.0 / code 8 |
| Modul | :launcher |
| Minimum Android | 8 / API 26 |
| compileSdk / targetSdk | 34 / 34 |
| Label TV | Shelby+ Launcher |

Pakej berasingan membolehkan ujian tanpa uninstall atau kehilangan data
prototaip keluarga yang sudah dipasang. Tiada profil anak, kuiz, had masa,
Accessibility service, pelayan web, port 8765 atau ADB dalaman dalam launcher ini.

**Baharu dalam 0.5.0:** [rupa baharu, wallpaper ikut waktu solat, cuaca, Mod Ramadan,
peringatan sebelum waktu dan kemas kini automatik](docs/LAUNCHER-0.5.0-MS.md).

**Baharu dalam 0.4.2:** [remote telefon](docs/REMOTE-TELEFON-MS.md) melalui browser — Home,
kelantangan, azan dan upload fail azan dari telefon.

**Baharu dalam 0.4.0:** reka bentuk Home yang lebih minimal dan azan automatik
apabila masuk waktu solat. Butiran: [0.4.0 — azan dan reka bentuk minimal](docs/LAUNCHER-0.4.0-MS.md).

[Screenshot APK 0.3.0, muat turun dan laporan ujian](docs/LAUNCHER-0.3.0-RESULTS.md).

## UI dan penggunaan

- Reka bentuk minimal: kad rata tanpa bingkai, cincin putih pada fokus, satu baris
  kapsyen. Wallpaper asal dengan lapisan gelap sekata untuk kebolehbacaan.
- Jam besar, format 12/24 jam, tarikh dan status rangkaian. Jam dan jadual
  solat dalam aplikasi menggunakan Asia/Kuala_Lumpur; jam sistem TV tidak diubah.
- Widget waktu solat JAKIM, zon pilihan sendiri, jadual tersimpan dan kiraan
  ke solat seterusnya apabila data sah tersedia. Tiada waktu contoh dipaparkan
  sebagai data sebenar. Zon dipilih ikut negeri dengan remote (atau taip kod).
- Azan automatik pada setiap waktu JAKIM yang dipilih: bunyi loceng asas atau fail
  azan (MP3) anda sendiri dari USB/storan, fail khas Subuh pilihan, ujian azan,
  BACK/OK untuk hentikan. Tiada azan dimainkan tanpa jadual sebenar.
- Dua kad bola sepak minimal: EPL dan Liga Super Malaysia; OK membuka butiran,
  keputusan, jadual, masa semakan dan pilihan kemas kini. EPL menggunakan ESPN;
  Liga Super Malaysia menggunakan TheSportsDB percuma secara berkala. Rekod lama diberi
  label tarikh, bukan digambarkan sebagai keputusan semasa.
- Baris aplikasi boleh diskrol kiri/kanan dengan D-pad; semua aplikasi TV
  yang boleh dibuka kekal dicapai, tanpa had lima aplikasi atau kad dimampatkan.
  Kad menggunakan ikon/banner sebenar daripada PackageManager TV.
- Semua aplikasi dalam grid; tahan OK untuk pin, buang pin, alih susunan atau
  membuka maklumat aplikasi. Pin mengutamakan susunan; aplikasi lain masih ada di baris.
- Fokus D-pad yang jelas dan animasi ringkas pilihan. Ruang tepi 5% secara
  lalai, dengan pilihan 3%/5%/7% dalam Tetapan Shelby bagi paparan yang terpotong.
- Tetapan wallpaper sendiri melalui pemilih fail Android apabila TV
  menyediakannya; pilihan latar minimal dan fallback jika fail tak dapat dibaca.
- Input TV dan tetapan menggunakan API/intent Android standard dengan fallback
  apabila firmware tidak menyediakannya.

Butiran liputan bola dan selang kemas kini: [panel bola](docs/FOOTBALL-MS.md).

Sumber waktu: [e-Solat JAKIM](https://www.e-solat.gov.my/).
Wallpaper asal dijana untuk projek ini; foto ruang tamu pengguna tidak dibundel.
Ikon/banner aplikasi pihak lain dibaca pada peranti, bukan digabungkan ke APK.

## Bina

JDK penuh 17, Gradle 8.9, AGP 8.5.2, Android SDK platform 34 dan build-tools
34.0.0. Wrapper Gradle menggunakan checksum SHA-256 tetap. Tiada kebergantungan
runtime pihak ketiga. Ujian JVM menggunakan JUnit 4.13.2 dan org.json 20240303 (ujian sahaja).

Semakan sumber dan debug untuk pengesahan sahaja:

```sh
bash ./gradlew --no-daemon :launcher:testDebugUnitTest :launcher:assembleDebug :launcher:lintDebug
```

APK bertandatangan juga boleh dibina oleh workflow **Launcher signed release**
(Actions → Run workflow) menggunakan kunci dalam *Secrets*
`SHELBY_LAUNCHER_KEYSTORE_B64` dan `SHELBY_LAUNCHER_KEYSTORE_PASSWORD`. Workflow
menolak APK yang sijilnya bukan kunci kekal Shelby+ (SHA-256 `a68870fd…ae51d4c`).

APK dengan kunci kemas kini kekal:

```sh
python3 scripts/build-launcher.py
```

Skrip itu memerlukan keystore dan kata laluan di luar git dalam direktori
`SHELBY_SIGNING_DIRECTORY`. Jangan menjana kunci pengganti untuk aplikasi yang
sudah dipasang. Jangan commit atau upload keystore/kata laluan sebagai artifak
awam. Binaan debug rawak daripada CI bukan saluran kemas kini.

## Ujian native

Workflow preview menggunakan emulator Android TV dan ADB emulator sahaja.
Sasaran ujian ialah APK bertandatangan yang sama dengan fail untuk disemak,
diambil daripada ref pengesahan dengan SHA-256 yang dijangka. Screenshot ialah
screencap Android daripada APK yang berjalan, bukannya ilustrasi HTML.

Emulator tidak mengesahkan remote fizikal, HDMI, streaming, suspend atau firmware
PRISM+. Hasil run dan batas sebenar mesti dibaca sebelum menganggap fungsi itu
disahkan pada TV pengguna. Tiada ujian menyentuh TV melalui LAN.

[Panduan semak UI dan pemasangan AirAPK](docs/LAUNCHER-SETUP-MS.md).

## Versi keluarga lama

`dev.shelbyplus.tv` / 0.1.0 ialah prototaip keluarga yang berbeza. Kodnya dikekalkan
untuk sejarah; workflow lamanya hanya boleh dijalankan secara manual. Jika
Accessibility lama masih aktif, matikan servis **Shelby+ kawalan keluarga** itu
sahaja sebelum menguji launcher baharu, kerana ia boleh terus menghadkan aplikasi
yang dibuka oleh mana-mana launcher.

[Dokumentasi keluarga lama](docs/LEGACY-FAMILY.md).
