# Shelby+ Launcher 0.2.0 — hasil semakan

Binaan preview asli Android TV, bukan panel web atau mockup.

- Source yang diuji: `9dcdf03`.
- APK: `shelby-plus-launcher-0.2.0-preview.apk`.
- Application ID: `dev.shelbyplus.launcher`.
- Activity: `dev.shelbyplus.launcher/.MainActivity`.
- SHA-256: `c997812aa1573f58e90e1ea669654f84ab370f402ea15d5b9bc7f62f6fe45bf1`.
- [GitHub Actions run berjaya](https://github.com/muhdkhairulazhary-ai/shelby-plus-tv/actions/runs/46525193449).
- [Artifak APK, screenshot dan laporan](https://github.com/muhdkhairulazhary-ai/shelby-plus-tv/actions/runs/46525193449/artifacts/15429083572).

13 unit tests lulus; release build dan Android lint lulus dengan sifar ralat.
Lint masih mempunyai amaran; binaan ini ialah preview untuk semakan.

Ujian native menggunakan Android TV 11/API 30, 1920×1080. APK bertandatangan
yang sama dipasang dan disahkan SHA-256. Navigasi D-pad dock/grid, BACK,
MENU/tetapan, aktiviti aktif dan proses stabil lulus tanpa launcher crash.
Home handler emulator kekal sama sebelum dan selepas ujian.

Zon WLY01 dipilih melalui UI tetapan native untuk ujian API JAKIM secara langsung.
Jadual kelihatan; tiada data waktu solat disuntik. Jam/tarikh launcher menggunakan
Asia/Kuala_Lumpur supaya sepadan dengan tarikh jadual JAKIM, tanpa mengubah zon
masa sistem TV. WLY01 hanyalah zon ujian; pengguna perlu memilih zon sendiri.

![Home sebenar daripada APK](images/launcher-0.2.0/home-prayer-zone.png)

![Tetapan native](images/launcher-0.2.0/settings.png)

![Semua aplikasi](images/launcher-0.2.0/all-apps.png)

Senarai aplikasi datang daripada aplikasi terpasang; emulator mempunyai sedikit
aplikasi berbanding TV sebenar. Modul launcher tidak mengandungi kawalan anak,
Accessibility service atau pelayan web.

PRISM+ fizikal, HDMI, pemilih fail USB dan kelakuan remote pengeluar belum diuji.
Tiada akses kepada TV pengguna dilakukan. Jangan pilih sebagai Home sebelum
semakan UI dan ujian sebagai aplikasi pada TV; rujuk [panduan AirAPK](LAUNCHER-SETUP-MS.md).
Launcher Google asal tidak dilumpuhkan, dinyahpasang atau diubah.
