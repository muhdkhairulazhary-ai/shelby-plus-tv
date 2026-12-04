# ADB Tools (Shelby+ 0.7.0)

Shelby+ boleh bersambung ke ADB TV sendiri (sama seperti AirAPK) untuk kerja yang biasanya perlu komputer.

## Persediaan sekali
1. Tetapan TV → Peranti → Tentang → tekan **Binaan** 7 kali.
2. Pilihan pembangun → hidupkan **USB debugging** dan **Network debugging** (TV lama), atau **Wireless debugging** (Android 11+).
3. Shelby+ → Tetapan → **ADB Tools** → **Sambungan**. Jika TV bertanya *Benarkan penyahpepijatan?*, pilih **Sentiasa benarkan**.

Wireless debugging (Android 11+) perlu dipasangkan sekali: ADB Tools → *Pasangkan Wireless debugging*, buka skrin *Pasangkan peranti dengan kod* di TV, kemudian taip kod 6 digit dalam kad **Pasangan ADB** di remote telefon (kad itu hanya muncul selama 5 minit selepas TV membukanya).

## Apa yang boleh dibuat
- **TV Debloat**: matikan / hidupkan semula aplikasi sistem. ★ = cadangan selamat, ● = sedang dimatikan.
- Paksa henti aplikasi, kosongkan cache semua aplikasi.
- Tetapkan Shelby+ sebagai Home.
- Pasang APK dari USB.
- Mula semula TV.

## Pengaman
- Hanya dari remote TV. Remote telefon tidak boleh menjalankan arahan ADB (ia hanya boleh hantar kod pasangan semasa TV membuka tetingkap pasangan).
- Aplikasi sistem hanya **dimatikan**, tidak dibuang. Semua boleh dihidupkan semula di TV Debloat.
- Komponen penting dilindungi: Android, tetapan, papan kekunci, remote/Bluetooth, rangkaian, pemasang, Google Play Services, Shelby+ sendiri.
- Hanya arahan tetap; nama pakej disemak. Setiap tindakan minta pengesahan.
- Kunci ADB Shelby+ disimpan dalam storan peribadi aplikasi. Untuk menarik balik akses: Pilihan pembangun → *Revoke USB debugging authorizations*.

Perpustakaan: libadb-android (Apache-2.0), Conscrypt (Apache-2.0), Bouncy Castle (MIT).

## 0.9.0
- **Sekat iklan**: Tetapan → Tetapan TV → Sekat iklan. Guna Private DNS Android (AdGuard DNS): *Iklan* atau *Iklan + keluarga*. YouTube biasanya tidak tersekat. Jika internet bermasalah, pilih *Mati*.
- **Papan kekunci & D-pad telefon**: hidupkan di TV (Tetapan → Remote telefon). Remote telefon boleh menaip teks (huruf/nombor/simbol biasa) dan menekan ▲▼◀▶ OK Back ⏯ melalui ADB. Tiada arahan lain dibenarkan; mati secara lalai.
- **Pemberitahuan pasukan kegemaran**: 15 minit sebelum perlawanan, gol dan keputusan, muncul di atas apa-apa aplikasi. Data percuma TheSportsDB dikemas kini setiap beberapa minit, jadi pemberitahuan gol boleh lewat.
