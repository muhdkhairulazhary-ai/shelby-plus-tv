# Remote telefon (Shelby+ 0.4.2)

Kawal Shelby+ dari browser telefon dalam Wi-Fi rumah — tiada aplikasi perlu dipasang.

## Mula
1. TV: **MENU → Tetapan → Remote telefon**. Remote dihidupkan dan TV menunjukkan
   alamat (contoh `http://192.168.1.23:8642`) serta kod 6 digit.
2. Telefon (Wi-Fi sama): buka alamat itu, masukkan kod. Telefon diingati selepas itu.
   Tip: *Add to Home Screen* supaya jadi seperti aplikasi.

## Boleh buat
- Home, kuat/perlahan, senyap
- **Gambar skrin TV** (0.5.1): di Home terus diambil; dalam aplikasi lain, Android minta
  pengesahan di TV setiap kali (tekan OK pada "Mula sekarang"). Kandungan dilindungi
  (contoh Netflix) mungkin keluar hitam. Gambar boleh disimpan ke telefon.
- Azan: hidup/mati, uji/hentikan, kelantangan 40–100%
- **Upload azan** dan **azan Subuh** terus dari telefon (MP3/M4A, < 40 MB). Fail yang
  bukan audio (contoh halaman HTML dari laman muat turun) ditolak.
- Buka aplikasi kegemaran, tukar zon waktu solat, lihat waktu solat hari ini

Anak panah, OK dan Kembali: gunakan remote dalam aplikasi **Google Home**.

## Keselamatan
- Mati secara lalai. Matikan atau *Lupakan semua telefon* di dialog yang sama.
- Hanya alamat rangkaian rumah (192.168.x, 10.x, 172.16–31.x); alamat awam ditolak.
- Kod 6 digit sah 10 minit, sekali guna; 5 cubaan salah = kunci 5 minit.
- Telefon menyimpan token rawak (HttpOnly, SameSite=Strict); TV hanya simpan hash-nya.
- Setiap arahan perlukan header khas dan Host berbentuk alamat IP — laman web lain
  tidak boleh menghantar arahan ke TV.
- Sambungan HTTP biasa dalam rumah (tiada HTTPS): jangan guna pada Wi-Fi awam.
