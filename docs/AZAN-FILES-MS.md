# Azan untuk binaan anda sendiri

Letak fail di folder `launcher/local-azan/` sebelum `python3 scripts/build-launcher.py`:

| Fail | Digunakan untuk |
|---|---|
| `azan.mp3` | Azan Zohor/Jumaat, Asar, Maghrib, Isyak (dan Subuh jika tiada fail Subuh) |
| `azan-subuh.mp3` | Azan Subuh |

Folder itu diabaikan oleh git: rakaman tidak dimuat naik ke repo awam, hanya
dimasukkan ke dalam APK yang anda bina. Fail yang dipilih dalam
*Tetapan → Suara azan* sentiasa diutamakan berbanding fail di sini.
