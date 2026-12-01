# Shelby+ Launcher — semak UI dahulu

Binaan launcher khusus, applicationId `dev.shelbyplus.launcher`, label
**Shelby+ Launcher**. Ia dipasang berasingan daripada prototaip keluarga
`dev.shelbyplus.tv`; pemasangan tidak memerlukan uninstall atau padam data lama.

Tiada profil anak, kuiz, had masa, Accessibility service, pelayan web atau ADB
dalaman dalam modul launcher ini. Ia tidak menggunakan port 8765, jadi tidak
berebut port dengan Shelby+ Remote. Tetapan Home asal tidak diubah oleh aplikasi,
skrip binaan atau ujian emulator.

## Sebelum dipasang

Semak screenshot **APK yang berjalan dalam emulator Android TV** dan laporan
ujian dalam run preview yang dipautkan bersama APK. Gambar wallpaper sahaja atau
ilustrasi HTML tidak dikira sebagai bukti UI APK.

Jika screenshot/emulator test belum tersedia atau gagal, binaan tersebut belum
diluluskan untuk dipilih sebagai Home. Jangan gunakan set-home-activity dahulu.

## Ujian sebagai aplikasi sahaja

1. Jika servis **Shelby+ kawalan keluarga** daripada prototaip lama masih aktif,
   matikan servis Shelby itu sahaja melalui Accessibility TV. Servis lama boleh
   terus menghadkan aplikasi walaupun aplikasi dibuka daripada launcher baharu.
2. Pasang APK launcher yang ditandatangani daripada fail/release yang diberikan.
   Label dalam senarai TV ialah **Shelby+ Launcher**, bukannya Shelby+ TV lama.
3. Dalam shell AirAPK, semak pemasangan:

```sh
pm path dev.shelbyplus.launcher
```

4. Buka launcher sebagai aplikasi:

```sh
am start -W -n dev.shelbyplus.launcher/.MainActivity
```

5. Uji Up/Down/Left/Right/OK/Back dengan remote sebenar. Pada 0.3.1, baris bawah
   boleh diskrol kiri/kanan sehingga aplikasi terakhir; tiada had lima aplikasi.
   Jika tepi masih terpotong, buka Tetapan Shelby → Ruang tepi skrin → 7%.
   Tetapan ini hanya mengubah ruang UI launcher, bukan tetapan sistem TV.
   Cuba dock, semua aplikasi,
   tetapan, pin aplikasi dan wallpaper. Pastikan teks, fokus dan kad tidak terpotong.
6. Pilih zon solat sebenar TV dalam tetapan launcher. Jadual datang daripada
   e-Solat JAKIM. Sebelum zon dipilih atau jika jadual tidak tersedia, launcher
   mesti menunjukkan keadaan itu dengan jujur, bukan waktu rekaan.
7. Uji membuka aplikasi, streaming, HDMI melalui menu input TV dan kembali ke
   launcher. Emulasi tidak mengesahkan HDMI/remote/firmware PRISM+ sebenar.

Menekan Home masih boleh membuka Google TV asal semasa ujian ini. Itu dijangka.
Tidak perlu tutup Shelby+ Remote untuk launcher baharu kerana tiada HTTP server.

## Bola sepak (0.3.0)

Kad EPL dan Liga Super Malaysia berada di sebelah jam. Dari dock, tekan UP
untuk ke waktu solat, UP sekali lagi ke Liga Super Malaysia, dan UP ke EPL.
Tekan OK untuk butiran; butang di atas menukar liga, Kemas kini menyemak semula,
dan BACK menutup butiran. Semua masa mula dipaparkan dalam MYT.

Kemas kini memerlukan internet pada TV, tanpa sambungan ADB berterusan atau
panel iPhone. EPL menggunakan ESPN; Liga Super Malaysia menggunakan TheSportsDB
percuma secara berkala. Senarai percuma boleh terhad dan bukan jadual semusim.
Lihat [batas liputan dan data tersimpan](FOOTBALL-MS.md).

## Selepas UI dan ujian TV diterima

Pemilihan sebagai Home ialah langkah berasingan selepas anda puas hati dengan UI
dan fungsi pada TV. Jangan jalankan arahan penukaran Home semata-mata untuk
melihat UI. Launcher Google tidak perlu dilumpuhkan atau dinyahpasang.

## Keluar dari ujian

Buka Google TV asal seperti maklumat anda:

```sh
am start -W -n com.google.android.apps.tv.launcherx/.home.HomeActivity
```

Jika perlu hentikan launcher ujian:

```sh
am force-stop dev.shelbyplus.launcher
```

Tidak perlu restore debloat, clear data, reset sistem atau re-enable pakej kerana
binaan ini tidak membuat perubahan tersebut.

## Tandatangan kemas kini

Binaan yang diserahkan menggunakan kunci launcher kekal yang disimpan di luar
git. Jangan gantikan dengan APK CI yang bertandatangan debug rawak. Keystore dan
kata laluan tidak dimuat naik sebagai artifak/release awam; simpan sandaran
peribadi supaya kemas kini kemudian boleh menggunakan kunci yang sama.

Kemas kini 0.3.0 → 0.3.1: pasang APK baharu di atas versi lama menggunakan
kunci yang sama. Jangan uninstall atau clear data; zon JHR02, wallpaper dan
pilihan terdahulu dikekalkan.
