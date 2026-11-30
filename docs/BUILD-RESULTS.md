# Binaan prototaip Shelby+ TV 0.1.0

30 November 2026. Commit aplikasi: `b97c61894d810242b40fcd71a3b3c9568866170f`.

- [Run GitHub Actions yang berjaya](https://github.com/muhdkhairulazhary-ai/shelby-plus-tv/actions/runs/46351584024).
- [Artifak APK](https://github.com/muhdkhairulazhary-ai/shelby-plus-tv/actions/runs/46351584024/artifacts/15346521598).
- [Laporan ujian dan lint](https://github.com/muhdkhairulazhary-ai/shelby-plus-tv/actions/runs/46351584024/artifacts/15346257554).
- [Arahan AirAPK dan rollback](AIRAPK-MS.md).

Repositori/artifak private: log masuk GitHub. Artifak disimpan 30 hari; simpan
ZIP dan APK di Files pada iPhone.

| Maklumat APK GitHub | Nilai |
|---|---|
| Nama fail | shelby-plus-tv-0.1.0-debug.apk |
| Pakej | dev.shelbyplus.tv |
| Aktiviti | dev.shelbyplus.tv.MainActivity |
| Komponen | dev.shelbyplus.tv/.MainActivity |
| Versi | 0.1.0 / versionCode 1 |
| Saiz | 61095 bait |
| Minimum / target SDK | 26 / 34 |
| Tandatangan | Debug, v2, apksigner verify lulus |

SHA-256 APK dari run tersebut:

```text
4ae916fded019267d6ad846c276c55e7b6f7802ff6304a70b126ce3d2c3baf4a
```

SHA-256 sijil penandatangan:

```text
dec5dcee63d0618bb1012dcaffc8d62408ef20174997c6088b7ac0cea71865a6
```

Artifak GitHub dimuat turun semula, checksum dipadankan dan tandatangan disahkan.
Metadata pakej/aktiviti dibaca daripada APK dengan aapt, bukan diteka daripada nama.

| Semakan | Keputusan |
|---|---|
| testDebugUnitTest di GitHub | 34 lulus, 0 gagal / ralat |
| assembleDebug | Lulus |
| lintDebug | Lulus: 0 ralat, 1 amaran |
| Sintaks JavaScript panel | Lulus |
| Ujian pelayar 390px dan 1440px | Lulus dengan mock API TV |
| Sambungan ke PRISM+ fizikal | Belum diuji |
| Kuota/Accessibility/azan pada PRISM+ | Belum diuji |

Amaran lint: DataExtractionRules mencadangkan fullBackupContent juga untuk
Android sebelum 12. allowBackup=false sudah ditetapkan; tiada sandaran automatik
yang disediakan dalam prototaip ini. Lint tidak diabaikan dalam workflow.

Ujian pelayar meliputi padanan, paparan baki masa, kelulusan tambahan, toggle
kunci aplikasi, pilihan zon, remote volume, mesej dengan aksara HTML, logout dan
overflow pada saiz telefon/desktop. Ia menguji panel dengan respons simulasi,
bukan service Android pada TV. Ujian JVM meliputi kuota, waktu rehat merentasi
tengah malam, tarikh Malaysia, PIN bersalt, token, kod luput/sekali guna/had cubaan,
pas kuiz, parser HTTP terbatas dan penolakan Origin/Host asing.

Tiada akses kepada TV pengguna digunakan. Google TV asal tidak diubah.
Ini binaan debug awal, bukan keluaran produksi atau parental lock anti-pintasan.
Wake, HDMI switching, notifikasi push dan bank kuiz lengkap belum ada.
Audio azan perlu diimport sendiri. Lihat README untuk batas penuh dan perbezaan
tandatangan antara run yang tidak mempunyai secret keystore kekal.
