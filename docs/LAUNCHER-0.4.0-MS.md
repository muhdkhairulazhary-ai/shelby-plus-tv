# Shelby+ Launcher 0.4.0 — azan dan reka bentuk minimal

## Azan bila masuk waktu

- Dijadualkan dengan `AlarmManager` (penggera tepat) pada waktu JAKIM bagi zon
  yang dipilih. Hanya satu penggera menunggu pada satu masa: waktu seterusnya.
- Berjalan walaupun aplikasi lain (YouTube, Netflix) sedang dibuka: azan meminta
  *audio focus* sementara, jadi media lain berhenti seketika dan sambung semula.
- Di Home, skrin "Masuk waktu …" dipaparkan. **OK** atau **BACK** menghentikan azan.
  Azan juga berhenti sendiri apabila selesai, apabila aplikasi lain mengambil
  audio, atau selepas 7 minit.
- Tidak dimainkan jika TV dalam standby, jika penggera tiba lebih 3 minit lewat,
  atau jika jadual sebenar tiada. Waktu tidak pernah dianggarkan.
- Penggera dipasang semula selepas TV dihidupkan, aplikasi dikemas kini atau jam
  sistem berubah. Apabila jadual bulan tamat, jadual baharu diambil selepas
  tengah malam.

### Tetapan (MENU → Tetapan → Waktu solat & azan)

| Tetapan | Fungsi |
|---|---|
| Zon waktu solat | Pilih negeri → zon, atau masukkan kod sendiri |
| Azan | Hidup / Mati (lalai: hidup apabila zon dipilih) |
| Waktu azan | Pilih Subuh, Zohor, Asar, Maghrib, Isyak |
| Suara azan | Fail azan sendiri, fail khas Subuh, atau bunyi loceng asas |
| Uji azan | Main sekarang pada kelantangan TV |

**Fail azan:** APK tidak membundel rakaman azan pihak lain. Salin fail MP3/M4A
azan ke USB atau storan TV, kemudian *Suara azan → Pilih fail azan*. Fail disalin
ke storan peribadi launcher (had 40 MB), jadi USB boleh dicabut selepas itu.
Tanpa fail, bunyi loceng lembut yang dijana launcher digunakan.

Kelantangan mengikut kelantangan media TV (butang volume remote).

## Reka bentuk

- Kad rata dengan isian lut sinar; tiada bingkai semasa rehat. Fokus = cincin
  putih dan sedikit membesar.
- Banner aplikasi tanpa teks bertindih; nama aplikasi yang difokus di baris kapsyen.
- Jalur waktu solat tanpa kotak; waktu seterusnya ditanda warna aksen.
- Tetapan dikumpulkan: Waktu solat & azan, Paparan, TV.

## Kebenaran baharu

`USE_EXACT_ALARM` / `SCHEDULE_EXACT_ALARM` (≤ Android 12L), `RECEIVE_BOOT_COMPLETED`,
`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`.
Masih tiada Accessibility, lokasi, ADB atau pelayan web.

## Ujian

- `AzanScheduleTest`, `MalaysiaZonesTest` (JVM).
- Workflow **Launcher CI**: ujian unit, APK debug, lint dan ujian emulator Android TV
  (termasuk *Uji azan* → skrin azan → BACK). APK debug CI hanya untuk semakan, bukan
  saluran kemas kini TV; gunakan `scripts/build-launcher.py` dengan kunci kekal.
