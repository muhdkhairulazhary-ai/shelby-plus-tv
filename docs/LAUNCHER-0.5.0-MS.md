# Shelby+ Launcher 0.5.0

## Rupa baharu
- Bar atas: shelby+, jam & tarikh Hijri di tengah, butang bulat Input · Remote telefon · Semua aplikasi · Tetapan.
- Hero besar: solat seterusnya + kiraan mundur + 5 cip waktu (OK pada cip = tukar zon).
- Kad **Hari ini**: cuaca bandar zon anda (Open-Meteo, tanpa izin lokasi) dan kiraan ke Ramadan.
- Baris **Bola sepak**: kad bulat dengan logo dua pasukan bertindih.
- Baris **Aplikasi** (banner) dan **dok kegemaran** terapung di bawah (↓ sekali lagi = semua aplikasi).
- Semua saiz ikut grid 1280×720, jadi sama rupa pada TV 720p dan 1080p.

## Wallpaper
Tiga ilustrasi asli (dijana oleh `tools/make_wallpapers.py`, bebas hak cipta):
**Bukit** (Subuh–Asar), **Gurun** (Asar–Isyak), **Gunung** (Isyak–Subuh). Mod *Automatik*
bertukar sendiri dengan pudar lembut. Boleh juga pilih satu, gambar sendiri (USB atau
**upload dari remote telefon**), atau latar gelap.

## Ramadan
Bila JAKIM menandakan bulan Ramadan, hero bertukar ke **Berbuka** (sebelum Maghrib) dan
**Imsak** (selepas Maghrib), dan kad menunjukkan hari ke-berapa serta waktu Imsak/Berbuka.
Sebelum Ramadan, kad menunjukkan anggaran hari lagi (tarikh sebenar ikut rukyah).

## Peringatan sebelum waktu
Notis kecil di atas apa-apa aplikasi, contoh *"Asar dalam 10 minit · 4:21 PM"*, dan sebelum
Imsak ketika Ramadan. Tetapan: Mati / 5 / 10 / 15 minit (lalai 10). Azan sendiri tetap
menjeda video (audio focus) seperti sebelum ini.

## Kemas kini automatik
Shelby+ menyemak *GitHub Releases* repo ini sekali sehari. Bila ada versi baharu, titik hijau
muncul pada butang Tetapan → **Kemas kini Shelby+**. APK dimuat turun, disemak **SHA-256**
dan **tandatangan sama** seperti versi terpasang, kemudian Android minta pengesahan. Kali
pertama, Android akan minta anda benarkan Shelby+ memasang aplikasi.

Release diterbitkan oleh workflow **Launcher signed release** (dari `main`).
