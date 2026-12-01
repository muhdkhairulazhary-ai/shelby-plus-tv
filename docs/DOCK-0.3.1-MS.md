# Shelby+ Launcher 0.3.1 — skrol aplikasi dan ruang tepi

Versi 0.3.0 mengehadkan baris Home kepada lima aplikasi dan menggunakan kad
berat sama tanpa skrol mendatar. Oleh itu menekan kanan pada aplikasi terakhir
tidak dapat menunjukkan aplikasi lain, walaupun aplikasi itu telah dipasang.

0.3.1 membuang had tersebut. Semua aplikasi TV yang boleh dibuka daripada
katalog peranti dimasukkan ke baris, dengan pin di hadapan. Kad mengekalkan
nisbah banner hampir 16:9; baris diskrol apabila fokus bergerak ke kiri/kanan.
Ruang di sekeliling kad memastikan sorotan fokus tidak dipotong oleh baris.
Penunjuk kedudukan muncul di bawah baris. DOWN masih membuka grid semua aplikasi.

## Paparan terpotong

Ruang tepi lalai ialah 5% pada keempat-empat sisi. Buka Tetapan Shelby →
Ruang tepi skrin untuk memilih 3%, 5% atau 7%. Jika TV masih memotong bahagian
bawah/tepi selepas kemas kini, cuba 7%. Kad bola turut menyesuaikan ketinggian
apabila ruang berkurang.

Ini hanya tetapan susun atur aplikasi. Tiada `wm overscan`, resolusi sistem,
kepadatan skrin TV atau pakej Google TV diubah. Rakaman telefon menunjukkan
aduan pada TV; pembaikan cloud tidak membuktikan tetapan overscan fizikal TV.

## Pasang kemas kini

Pasang `shelby-plus-launcher-0.3.1-preview.apk` di atas versi 0.3.0 menggunakan
AirAPK. Application ID masih `dev.shelbyplus.launcher`, versionCode meningkat
kepada 4, dan sijil tandatangan kekal sama. **Jangan uninstall atau clear data**;
zon JHR02, wallpaper dan pilihan sedia ada kekal dalam data aplikasi.

Buka sebagai aplikasi melalui shell AirAPK:

```sh
am start -W -n dev.shelbyplus.launcher/.MainActivity
```

Tekan kanan hingga ke aplikasi terakhir, kemudian kiri untuk kembali ke
permulaan. Tidak perlu menukar Home, mematikan launcher Google atau melakukan
debloat untuk menguji pembaikan ini.
