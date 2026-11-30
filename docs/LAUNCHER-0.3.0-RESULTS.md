# Shelby+ Launcher 0.3.0 — hasil pengesahan

Dua kad bola sepak minimal pada Home, dengan butiran keputusan/jadual,
pertukaran liga, masa semakan dan kemas kini manual melalui remote.

- APK: `shelby-plus-launcher-0.3.0-preview.apk` (1,910,600 bait).
- Application ID: `dev.shelbyplus.launcher`.
- Activity: `dev.shelbyplus.launcher/.MainActivity`.
- Versi: 0.3.0 / versionCode 3.
- SHA-256: `159b32d49a2bac5709c46afb0c50d2171400142ac45fb0ad714792604a3afe70`.
- Source run: `c9e30af` (kod aplikasi sama dengan `37adc2b`).
- [Run GitHub Actions berjaya](https://github.com/muhdkhairulazhary-ai/shelby-plus-tv/actions/runs/46529890175).
- [Artifak APK, screenshot dan laporan](https://github.com/muhdkhairulazhary-ai/shelby-plus-tv/actions/runs/46529890175/artifacts/15431760835).

## Semakan

29 unit tests lulus: 16 bagi parsing/status/tarikh bola sepak, 7 waktu solat
dan 6 katalog aplikasi. Release build, tandatangan APK dan Android lint lulus;
lint sifar ralat dengan 13 amaran. Kunci tandatangan kekal sama seperti 0.2.0.

APK bertandatangan di atas dipasang pada emulator Android TV 11/API 30,
1920×1080, dan SHA-256 disahkan. Navigasi kad bola melalui D-pad, OK membuka
butiran, RIGHT/OK menukar kandungan kepada Malaysia, dan BACK menutup panel.
Nama tab sahaja tidak dikira sebagai bukti pertukaran kandungan: laporan
mengesahkan teks sumber TheSportsDB Malaysia, skor keputusan, masa semakan
dan label kemas kini berkala benar-benar kelihatan.

Dock/grid, BACK, MENU/tetapan, aktiviti aktif, proses stabil dan ketiadaan
launcher crash turut disemak. Home handler emulator kekal sama. Tiada data
bola atau jadual solat disuntik ke aplikasi untuk screenshot. Sumber EPL ialah
ESPN; sumber Malaysia ialah TheSportsDB V1 percuma.

![Home daripada APK sebenar](images/launcher-0.3.0/home-prayer-zone.png)

![Butiran EPL](images/launcher-0.3.0/football-epl.png)

![Butiran Malaysia dan keputusan](images/launcher-0.3.0/football-malaysia.png)

WLY01 dipilih melalui tetapan native untuk ujian JAKIM sahaja; pengguna perlu
memilih zon sendiri. Gambar dan keputusan perlawanan ialah tangkapan masa
ujian, bukan jaminan bahawa ia masih keputusan terkini apabila dokumen dibaca.

## Batas yang perlu diketahui

Malaysia ialah kemas kini berkala; endpoint percuma boleh mengehadkan senarai
kepada satu keputusan dan satu perlawanan seterusnya. Tiada janji livescore
Malaysia atau jadual semusim lengkap. EPL hanya berlabel LANGSUNG apabila
status dan kesegaran sumber membenarkannya; rekod lama/tersimpan dilabel.
Rujuk [liputan sumber](FOOTBALL-MS.md).

PRISM+ fizikal, remote pengeluar, HDMI, streaming dan pemilih fail USB belum
diuji. Tiada akses cloud kepada TV pengguna. Tiada kawalan anak, servis
Accessibility, pelayan web, pakej sistem diubah atau penukaran Home dilakukan.
[Semak UI dan uji sebagai aplikasi dahulu](LAUNCHER-SETUP-MS.md).
