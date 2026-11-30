# Legacy: prototype keluarga 0.1.0

Versi ini bukan binaan launcher baharu. Rujukan sejarah sahaja.

# Shelby+ TV

Prototaip Android TV untuk keluarga sendiri: Home, waktu solat, audio azan pilihan
sendiri, kuiz ringkas, had masa hiburan, dan panel ibu bapa dalam Safari iPhone
pada Wi-Fi yang sama. Dibina berasingan daripada Glass TV; tiada kod atau aset
SahabatXpert digunakan. Nama dan reka bentuk Shelby+ adalah untuk projek ini.

**Versi 0.1.0 ialah prototaip untuk diuji, bukan parental lock yang kebal pintasan.**
Google TV kekal aktif. Tiada root, debloat, pengubahsuaian pakej sistem, ADB
dalaman, pemadaman cache aplikasi lain atau pertukaran Home secara automatik.

## Identiti

- Application ID: `dev.shelbyplus.tv`.
- Aktiviti: `dev.shelbyplus.tv.MainActivity`.
- Komponen: `dev.shelbyplus.tv/.MainActivity`.
- Nama APK Actions: `shelby-plus-tv-0.1.0-debug.apk`.
- Minimum Android 8 / API 26; sasaran ujian pengguna ialah PRISM+ Android TV 11.
- Label pada TV: **Shelby+ TV**.

## Apa yang dilaksanakan

| Fungsi | Pelaksanaan awal |
|---|---|
| Home TV | UI native, senarai aplikasi TV, navigasi remote / D-pad |
| Profil anak | Maksimum 5; nama panggilan, umur 3–18, had 1–360 minit; pertukaran melalui panel ibu bapa |
| Kuiz | 3 soalan sebelum aplikasi terpilih; dua kumpulan umur; 6 soalan contoh keseluruhan, bukan bank pembelajaran lengkap |
| Had masa | Jumlah masa aplikasi dikawal untuk profil aktif; milisaat, disimpan setiap 5 saat; reset harian Malaysia |
| Peraturan | Per profil/aplikasi: dikawal, kuiz, kunci manual; waktu rehat keluarga |
| Tambahan masa | Anak minta di TV; ibu bapa lulus/tolak +15 minit; luput pada hari yang sama |
| Kawalan iPhone | Home Shelby, Back, volume, Sleep, buka aplikasi melalui gate |
| Mesej | Paparan TV dan resit selepas anak menekan “Dah baca” |
| Solat | Jadual bulanan HTTPS daripada e-Solat JAKIM, simpan pada TV, kemas kini pada 00:03 |
| Azan | Upload audio 1 saat–10 minit, maksimum 5 MB; alarm dan audio focus; notifikasi stop, paparan solat jika Accessibility membenarkan |
| Padanan | PIN TV 6 digit; kod sekali guna 5 minit; maksimum 5 cubaan/minit; satu token telefon aktif, sah 30 hari |

## Batas yang perlu diketahui

- Accessibility mesti dihidupkan oleh ibu bapa pada TV untuk mengira masa dan
  mengawal aplikasi yang dibuka di luar Shelby. Tanpanya, kuiz/kunci manual hanya
  terpakai apabila dibuka melalui Shelby; pengiraan dan had masa harian tidak aktif.
  Service menerima nama pakej melalui window events; **tidak** meminta kandungan skrin.
- Ini bukan Device Owner/kiosk. Tetapan sistem, force-stop/uninstall, menutup
  Accessibility atau mengubah masa TV boleh memintas kawalan. Masa selepas proses
  dimatikan/terputus tidak dapat dihitung dengan pasti. Jangan anggap aplikasi ini
  kawalan keselamatan untuk anak tanpa ujian dan pengawasan ibu bapa.
- Pengiraan adalah untuk profil yang dipilih ibu bapa, bukan pengenalan automatik
  siapa sedang menonton. Tiada pengesanan muka atau mikrofon.
- Belum diuji pada TV fizikal, HDMI, streaming, suspend, reboot, Sleep atau
  firmware PRISM+. Browser tests menggunakan respons API simulasi, bukan sambungan TV.
- Wake dari TV mati, HDMI switching, kawalan luar rumah, notifikasi push iPhone,
  laporan mingguan, kuiz Jawi/Sirah lengkap dan keluaran App Store/Play Store belum ada.
- Jadual solat menggunakan kod zon pilihan sendiri dan Asia/Kuala_Lumpur.
  Tiada lokasi GPS. Jika jadual hari ini tiada, UI menyatakan jadual tidak tersedia;
  ia tidak mencipta waktu solat. TV mati sepenuhnya tidak boleh memainkan azan.
- Tiada audio azan dibundel. Import fail milik sendiri/berizin dahulu. Audio
  penstriman aplikasi lain mungkin tidak berhenti jika aplikasi itu mengabaikan audio focus.

## Data dan sambungan

Panel dilayan oleh TV sendiri melalui `http://IP-TV:8765`. Tiada backend berbayar,
akaun awan, analitik atau penghantaran data anak ke server pembangun.
Internet digunakan untuk jadual JAKIM, bukan pemantauan anak.

HTTP LAN ini **tidak disulitkan**. Gunakan Wi-Fi peribadi yang dipercayai sahaja;
jangan port-forward, dedahkan ke internet atau gunakan pada Wi-Fi awam.
Kod dan token masih boleh dipintas oleh penyerang yang menguasai rangkaian.
Host mesti IP tempatan TV; Origin berbeza ditolak, tiada CORS, tiada API sensitif
tanpa token, permintaan/badan/thread dibatasi. Token disimpan sebagai hash pada
TV dan dalam sessionStorage tab iPhone; tutup tab mungkin memerlukan padanan baharu.
Padanan baharu membatalkan telefon lama. PIN menggunakan PBKDF2-SHA256 bersalt,
120000 iterasi; cubaan PIN dihadkan pada UI TV. Android backup dimatikan.

Nama anak, peraturan, penggunaan, mesej dan audio disimpan dalam sandbox aplikasi
TV. Uninstall atau clear data akan memadamnya. Tiada backup awan disediakan lagi.
Jangan beri PIN kepada anak. Batal padanan pada TV jika telefon hilang.

## Bina dan semak

JDK penuh 17, Android SDK platform 34, build-tools 34.0.0. Gradle wrapper 8.9
(SHA-256 disahkan) dan Android Gradle Plugin 8.5.2. Tiada library runtime pihak
ketiga; ujian menggunakan JUnit 4.13.2. Gradle wrapper ialah Gradle rasmi
(Apache 2.0): https://github.com/gradle/gradle/tree/v8.9.0.

```sh
bash ./gradlew --no-daemon testDebugUnitTest assembleDebug lintDebug
node --check app/src/main/assets/app.js
```

Output: `app/build/outputs/apk/debug/app-debug.apk`.
GitHub Actions menamakan output, mengesahkan tandatangan dan memuat naik APK,
checksum, metadata serta laporan. Lint mesti lulus, bukan diabaikan.

Ujian panel berasingan, dengan mock API peranti:

```sh
python3 -m http.server 3000 --bind 127.0.0.1 --directory app/src/main/assets
# Di terminal kedua, selepas memasang playwright dalam persekitaran ujian:
python3 tests/test_panel.py
```

Default browser ujian `/usr/bin/chromium`; tetapkan `SHELBY_BROWSER` jika berbeza.
Ujian ini tidak membuktikan service Android berfungsi pada TV.

## Kunci tandatangan

APK debug untuk ujian keluarga, bukan keluaran produksi. Actions menerima secret
pilihan `SHELBY_DEBUG_KEYSTORE_B64` berisi base64 Android debug.keystore (alias
androiddebugkey / password android). Tanpanya, runner baharu menjana kunci baharu.
APK run kemudian mungkin tidak boleh mengemas kini APK run awal. **Simpan APK
pertama; jangan uninstall untuk mengatasi signature mismatch tanpa memahami
bahawa data profil/peraturan akan dipadam.** Sambungan Codex ketika penyediaan
tidak mempunyai izin mengurus Actions secrets (HTTP 403). Simpan keystore binaan
tempatan di tempat selamat jika mahu digunakan pada binaan akan datang; jangan
commit atau upload keystore sebagai artifak repositori.

Langkah pemasangan / pembatalan: [docs/AIRAPK-MS.md](AIRAPK-MS.md).

Rujukan fungsi sahaja:
[SahabatXpert TV](https://play.google.com/store/apps/details?id=my.sahabatxpert.tv).
Sumber waktu: [e-Solat JAKIM](https://www.e-solat.gov.my/).
