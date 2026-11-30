# Bola sepak — Shelby+ Launcher 0.3.0

Dua kad pada bahagian kanan Home, EPL dan Liga Super Malaysia. Tiada iklan,
video automatik, log masuk atau server berbayar. Pilih kad dengan D-pad dan
tekan OK untuk butiran; tukar liga dengan butang di atas, tatal senarai,
tekan BACK untuk pulang. Butang Kemas kini meminta semakan semula.

Nama pasukan, skor dan status datang daripada ESPN; tiada jadual/skor rekaan
dibundel dalam aplikasi. Waktu mula dalam MYT (Asia/Kuala_Lumpur). Skor 0–0
yang wujud dalam rekod perlawanan belum bermula dipaparkan sebagai `vs`.
Penalti, ditunda, dibatalkan, tergantung dan data langsung yang luput mempunyai
paparan berasingan. Minit tidak dianggarkan oleh jam aplikasi.

## Sumber dan batas liputan

- EPL: https://www.espn.com/soccer/scoreboard/_/league/eng.1
- Liga Super Malaysia: https://www.espn.com/soccer/scoreboard/_/league/mys.1
- HTTPS data: `https://site.api.espn.com/apis/site/v2/sports/soccer/{league}/scoreboard`
- Slug sumber disahkan dalam setiap respons: `eng.1` atau `mys.1`.

Ini endpoint awam tanpa kunci, bukan kontrak API berbayar atau jaminan liputan.
Sumber boleh berubah, lewat atau tidak menyediakan jadual musim semasa.
Dalam semakan 1 Disember 2026 MYT, respons Liga Super Malaysia lalai
masih memberi keputusan bertarikh 17 Mei 2026; respons bertarikh semasa kosong.
Aplikasi menunjukkan **Rekod lama** dan tarikh asal, serta amaran bahawa data
terkini belum tersedia dalam butiran. Tarikh semakan rangkaian tidak menjadikan
perlawanan lama sebagai perlawanan baharu. Tiada dakwaan akses feed rasmi MFL.

Permintaan menyemak tarikh Malaysia hari ini, hari sebelumnya (untuk perlawanan
yang merentasi tengah malam), serta matchday lalai yang dipilih sumber. Senarai
ini mengikut liputan respons; ia bukan jadual lengkap seluruh musim. Rekod
berganda digabungkan dengan ID perlawanan.

## Kemas kini dan luar talian

Semakan dijadualkan oleh aktiviti yang kelihatan sahaja: sekitar lima minit,
atau satu minit jika sumber mempunyai perlawanan sedang berlangsung. Semakan
manual dihadkan sekurang-kurangnya 30 saat antara permintaan. Tiada servis
belakang tabir atau penggera; apabila launcher ditinggalkan, tiada polling
baharu, walaupun permintaan yang sudah bermula boleh menyelesaikan cache.

Label LANGSUNG memerlukan status langsung daripada sumber dan respons berusia
kurang dua minit, serta waktu perlawanan munasabah. Selepas itu label menjadi
Skor tersimpan. Tiada skor langsung olok-olok semasa internet terputus.

Cache sah dikekalkan jika rangkaian gagal. Waktu semakan terakhir ditunjukkan;
paparan lama ditanda Tersimpan, dengan mesej kegagalan sumber apabila berkaitan.
Timeout rangkaian dan saiz respons dibataskan. Tiada kebenaran sistem tambahan
ditambah, tiada pakej Google TV diubah, dan tiada sambungan kepada TV pengguna
dijalankan daripada cloud.
