# Bola sepak — Shelby+ Launcher 0.3.0

Dua kad pada bahagian kanan Home, EPL dan Liga Super Malaysia. Tiada iklan,
video automatik, log masuk atau server berbayar. Pilih kad dengan D-pad dan
tekan OK untuk butiran; tukar liga dengan butang di atas, tatal senarai,
tekan BACK untuk pulang. Butang Kemas kini meminta semakan semula.

Nama pasukan, skor dan status datang daripada sumber rangkaian. Tiada jadual
atau skor rekaan dibundel dalam aplikasi. Waktu mula dalam MYT
(Asia/Kuala_Lumpur), dengan masa semakan berasingan daripada tarikh perlawanan.
Skor 0–0 bagi perlawanan yang belum bermula dipaparkan sebagai `vs`.

## Sumber

- EPL: [ESPN](https://www.espn.com/soccer/scoreboard/_/league/eng.1).
  HTTPS: `https://site.api.espn.com/apis/site/v2/sports/soccer/eng.1/scoreboard`.
  Slug liga disahkan dalam setiap respons. Semakan meliputi tarikh Malaysia
  hari ini, hari sebelumnya (perlawanan merentasi tengah malam) dan matchday
  lalai yang dipilih sumber. Rekod berganda digabungkan dengan ID perlawanan.
- Liga Super Malaysia: [TheSportsDB](https://www.thesportsdb.com/league/4792).
  Endpoint V1 `eventspastleague.php?id=4792` dan
  `eventsnextleague.php?id=4792` menggunakan kunci awam percuma `123` yang
  [didokumenkan penyedia](https://www.thesportsdb.com/documentation).
  ID liga setiap rekod disahkan `4792`. Masa sumber UTC ditukar kepada MYT.

**Senarai bukan jadual lengkap semusim.** TheSportsDB percuma boleh mengehadkan
bilangan perlawanan dalam respons (semasa semakan, satu keputusan terdahulu dan
satu perlawanan seterusnya). Sumber dipilih kerana ia menyediakan rekod musim
semasa Liga Super Malaysia ketika feed ESPN Malaysia masih memaparkan rekod lama.
Tiada bayaran/langganan diwujudkan dan tiada private API key diperlukan.

EPL boleh menunjukkan label LANGSUNG jika sumber menyatakan perlawanan sedang
berlangsung dan respons masih segar. Liga Super Malaysia menggunakan **kemas
kini berkala**, bukan janji livescore. TheSportsDB menawarkan livescore pada
peringkat premium; modul ini menggunakan V1 percuma sahaja.

Ketepatan masa, perubahan jadual dan liputan bergantung pada sumber. Endpoint
boleh berubah atau tidak tersedia. Ini bukan feed rasmi MFL atau kontrak API
berbayar. Rekod lama sentiasa dilabel bersama tarikh asal, dan butiran memberi
amaran jika data terkini belum tersedia. Tarikh semakan rangkaian tidak
menjadikan perlawanan lama sebagai perlawanan baharu.

## Kemas kini dan luar talian

Semakan dijadualkan oleh aktiviti yang kelihatan sahaja: sekitar lima minit,
atau satu minit jika sumber mempunyai status perlawanan sedang berlangsung.
Semakan manual dihadkan sekurang-kurangnya 30 saat antara permintaan. Tiada
servis belakang tabir atau penggera; selepas launcher ditinggalkan tiada polling
baharu. Permintaan yang sudah bermula boleh menyelesaikan cache.

Label LANGSUNG memerlukan status langsung ESPN, respons berusia kurang dua
minit dan waktu perlawanan yang munasabah. Selepas itu label menjadi Skor
tersimpan. Minit permainan tidak dianggarkan oleh jam aplikasi. Keadaan ditunda,
dibatalkan, digantung, dihentikan dan waktu mula belum disahkan dipaparkan
berasingan. Skor yang hilang tidak digantikan dengan sifar.

Cache sah dikekalkan jika rangkaian gagal. Masa semakan terakhir, label Tersimpan
dan mesej kegagalan sumber ditunjukkan apabila berkaitan. Timeout dan saiz
respons dibataskan. Tiada kebenaran sistem tambahan, perubahan pakej Google TV
atau sambungan daripada cloud kepada TV pengguna.
