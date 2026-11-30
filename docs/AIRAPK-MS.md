# Uji Shelby+ TV dengan iPhone dan AirAPK

Codex tidak mempunyai akses kepada TV. Jalankan sendiri satu arahan setiap kali
dalam **ADB shell AirAPK**, tanpa awalan `adb shell`. Launcher asal kekal aktif;
jangan gunakan skrip debloat/pemasangan Glass TV untuk aplikasi ini.

## Sebelum memasang

```sh
getprop ro.product.model
```

```sh
getprop ro.build.version.sdk
```

```sh
am get-current-user
```

Android TV 11 sepatutnya API 30. Arahan pemasangan di bawah untuk user 0;
jika pengguna semasa bukan 0, minta arahan disesuaikan dahulu.

Semak dan simpan Home asal:

```sh
cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
```

Maklumat asal anda: `com.google.android.apps.tv.launcherx/.home.HomeActivity`.
Salin output semasa dan simpan pada iPhone. Simpan juga keadaan Accessibility
sebelum menghidupkan Shelby:

```sh
settings --user 0 get secure enabled_accessibility_services
```

```sh
pm list packages -d
```

```sh
pm path dev.shelbyplus.tv
```

Jika pakej sudah dipasang, jangan padam/uninstall; semak versi dan tandatangannya
sebelum menggantikan. Uninstall memadam profil, peraturan, audio dan padanan.

## Pasang dan buka

Dalam Safari, buka run Actions yang berjaya dalam repositori private anda, log
masuk GitHub dan muat turun artifak `shelby-plus-tv-0.1.0`. Ekstrak ZIP dalam Files.
Fail APK: **shelby-plus-tv-0.1.0-debug.apk**. Simpan ZIP/APK, checksum dan metadata.
Artifak Actions disimpan 30 hari.

Gunakan fungsi pemasangan APK AirAPK daripada Files jika tersedia dalam versi
anda. Jika anda hanya memindahkan APK ke TV, letakkan pada
`/data/local/tmp/shelby-plus-tv.apk`, kemudian jalankan:

```sh
sha256sum /data/local/tmp/shelby-plus-tv.apk
```

Padankan dengan SHA256SUMS.txt dari run tersebut, kemudian:

```sh
pm install --user 0 -r /data/local/tmp/shelby-plus-tv.apk
```

Langkau arahan itu jika AirAPK sudah memasangnya secara langsung. Jangan jalankan
pm install jika fail hanya ada di iPhone dan belum dipindahkan ke lokasi TV itu.
Jika firmware menolak APK, berhenti dan kongsi ralat; jangan matikan perlindungan
atau mengubah pakej sistem.

Sahkan pakej/versi:

```sh
pm path dev.shelbyplus.tv
```

```sh
dumpsys package dev.shelbyplus.tv | grep -E 'versionCode=|versionName='
```

Jangka versionCode=1 dan versionName=0.1.0. Buka sebagai aplikasi:

```sh
am start -W -n dev.shelbyplus.tv/.MainActivity
```

**Jangan tukar default Home pada peringkat ujian ini.** Label dalam senarai
aplikasi TV ialah Shelby+ TV. Tekan Home boleh membawa semula ke Google TV;
itu dijangka. Tiada launcher asal dilumpuhkan atau dinyahpasang.

## Padankan Safari iPhone

1. Pada TV: Ibu bapa → tetapkan PIN 6 digit dan ulang PIN. Simpan PIN sendiri.
2. Pada TV: Ibu bapa → Hidupkan panel & paparkan kod padanan.
3. Buka URL `http://IP-TV:8765` yang **sebenarnya tertera pada TV** dalam Safari.
   Jangan guna IP awan Codex. Sambung iPhone dan TV ke Wi-Fi rumah yang sama.
4. Masukkan kod enam digit daripada TV. Ia luput dalam 5 minit dan sekali guna.
5. Jika gagal: semak URL/IP, izin Local Network iPhone dan Wi-Fi client/guest
   isolation. Jangan port-forward pada router.

Panel menggunakan HTTP tanpa TLS, untuk Wi-Fi rumah dipercayai sahaja. Tab baharu
mungkin perlu dipadankan semula. Tiada kawalan dari luar rumah dan tiada wake dari
TV mati. Satu telefon aktif sahaja dalam prototaip ini.

## Aktifkan dan uji satu aplikasi dahulu

1. Ibu bapa baca penerangan Accessibility dalam aplikasi.
2. Buka tetapan Accessibility melalui butang Shelby pada TV. Hidupkan
   **Shelby+ kawalan keluarga** sendiri. Tidak perlu arahan settings put.
3. Dalam panel iPhone, pilih profil dan tetapkan had sementara 1 minit.
4. Pada satu aplikasi hiburan sahaja, tandakan Dikawal dan Kuiz.
5. Buka aplikasi melalui Shelby: jawab tiga soalan; ia sepatutnya membuka aplikasi.
6. Selepas 1 minit aplikasi berada di hadapan, gate sepatutnya muncul. Uji juga
   membuka aplikasi itu melalui Google TV asal. Jika Accessibility tidak aktif,
   laluan luar Shelby tidak dilindungi dan masa tidak dihitung—jangan anggap kawalan berjaya.
7. Di TV, minta tambahan masa. Di Safari, luluskan +15 minit. Tekan Semak semula
   di TV. Kunci manual/waktu rehat tetap mengatasi masa tambahan.
8. Uji kunci manual, pertukaran profil, Home, HDMI, streaming, suara remote dan
   Wi-Fi sebelum memilih aplikasi lain untuk dikawal.
9. Uji mesej ke TV dan resit Dibaca; uji volume. Cuba Sleep hanya ketika tiada
   orang menonton. Sleep bergantung firmware; jangan anggap ia boleh wake semula.

Profil ialah pilihan ibu bapa, bukan pengesanan anak secara automatik. Accessibility
boleh dihentikan dalam Settings; prototaip bukan kiosk anti-pintasan.

## Solat dan audio azan

1. Dalam tab Solat, pilih kod zon lokasi TV sebenar daripada e-Solat JAKIM.
2. Ambil jadual bulan ini dan bandingkan lima waktu dengan portal rasmi.
3. Pilih audio sendiri/berizin di Files; muat naik maksimum 5 MB / 10 minit.
4. Uji bunyi sekali, dan cuba Hentikan bunyi. Audio mesti boleh dimainkan TV.
5. Hidupkan Mainkan azan. Android 11 tidak memerlukan izin exact alarm tambahan;
   Android 12+ mungkin memerlukannya. Notifikasi Android 13+ juga mempunyai izin.
6. Perhatikan satu waktu sebenar. Uji semula selepas reboot dan suspend sebelum
   bergantung padanya. Tiada azan apabila TV dimatikan sepenuhnya.

Jadual disimpan pada TV dan diperbaharui 00:03; tiada pengiraan waktu rekaan jika
API gagal. Jika hari ini tidak tersedia, kemas kini melalui panel. Tiada audio
azan pihak lain dibundel dalam APK.

## Henti dan rollback

Pilihan biasa: di Shelby → Ibu bapa → Matikan panel iPhone; batalkan padanan.
Di Settings Android → Accessibility, matikan **Shelby sahaja**. Jangan gantikan
seluruh senarai Accessibility kerana ia mungkin mengandungi service lain.
Pilih Home asal dengan remote, atau buka komponen asal anda:

```sh
am start -W -n com.google.android.apps.tv.launcherx/.home.HomeActivity
```

Jika perlu hentikan Shelby serta audio dan panel dengan segera:

```sh
am force-stop dev.shelbyplus.tv
```

Tiada set-home-activity, pm disable-user, pm enable, reset DNS, debloat restore,
factory reset atau perubahan pakej sistem diperlukan. Jika default Home pernah
diubah secara berasingan di luar panduan ini, maklumkan sebelum arahan tambahan.

Uninstall pilihan, **selepas anda memutuskan untuk memadam semua data Shelby**:

```sh
pm uninstall dev.shelbyplus.tv
```

Ini hanya membuang aplikasi Shelby yang baru dipasang, bukan Glass TV atau Google TV.
