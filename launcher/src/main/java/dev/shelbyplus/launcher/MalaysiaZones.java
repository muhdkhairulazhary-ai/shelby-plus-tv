package dev.shelbyplus.launcher;

/** JAKIM e-Solat zones, grouped by state, so a TV remote can pick one without typing. */
final class MalaysiaZones {
    record Zone(String code,String areas) {}
    record State(String name,Zone[] zones) {}
    private MalaysiaZones(){}
    private static Zone z(String code,String areas){return new Zone(code,areas);}
    static final State[] STATES={
        new State("Johor",new Zone[]{z("JHR01","Pulau Aur, Pulau Pemanggil"),z("JHR02","Johor Bahru, Kota Tinggi, Mersing, Kulai"),z("JHR03","Kluang, Pontian"),z("JHR04","Batu Pahat, Muar, Segamat, Gemas, Tangkak")}),
        new State("Kedah",new Zone[]{z("KDH01","Kota Setar, Kubang Pasu, Pokok Sena"),z("KDH02","Kuala Muda, Yan, Pendang"),z("KDH03","Padang Terap, Sik"),z("KDH04","Baling"),z("KDH05","Bandar Baharu, Kulim"),z("KDH06","Langkawi"),z("KDH07","Puncak Gunung Jerai")}),
        new State("Kelantan",new Zone[]{z("KTN01","Kota Bharu, Bachok, Machang, Pasir Mas, Pasir Puteh, Tanah Merah, Tumpat, Kuala Krai"),z("KTN02","Gua Musang, Jeli, Lojing")}),
        new State("Melaka",new Zone[]{z("MLK01","Seluruh negeri Melaka")}),
        new State("Negeri Sembilan",new Zone[]{z("NGS01","Tampin, Jempol"),z("NGS02","Jelebu, Kuala Pilah, Rembau"),z("NGS03","Port Dickson, Seremban")}),
        new State("Pahang",new Zone[]{z("PHG01","Pulau Tioman"),z("PHG02","Kuantan, Pekan, Muadzam Shah"),z("PHG03","Jerantut, Temerloh, Maran, Bera, Chenor, Jengka"),z("PHG04","Bentong, Lipis, Raub"),z("PHG05","Genting Sempah, Janda Baik, Bukit Tinggi"),z("PHG06","Cameron Highlands, Genting Highlands, Bukit Fraser"),z("PHG07","Rompin")}),
        new State("Perak",new Zone[]{z("PRK01","Tapah, Slim River, Tanjung Malim"),z("PRK02","Ipoh, Kuala Kangsar, Sungai Siput, Batu Gajah, Kampar"),z("PRK03","Lenggong, Pengkalan Hulu, Gerik"),z("PRK04","Temengor, Belum"),z("PRK05","Teluk Intan, Bagan Datuk, Seri Iskandar, Lumut, Sitiawan, Pangkor"),z("PRK06","Taiping, Selama, Bagan Serai, Parit Buntar"),z("PRK07","Bukit Larut")}),
        new State("Perlis",new Zone[]{z("PLS01","Kangar, Padang Besar, Arau")}),
        new State("Pulau Pinang",new Zone[]{z("PNG01","Seluruh negeri Pulau Pinang")}),
        new State("Sabah",new Zone[]{z("SBH01","Sandakan (Timur), Bukit Garam, Sukau"),z("SBH02","Beluran, Telupid, Pinangah, Sandakan (Barat)"),z("SBH03","Lahad Datu, Kunak, Semporna, Tungku"),z("SBH04","Tawau, Balong, Merotai, Kalabakan"),z("SBH05","Kudat, Kota Marudu, Pitas, Pulau Banggi"),z("SBH06","Gunung Kinabalu"),z("SBH07","Kota Kinabalu, Ranau, Kota Belud, Tuaran, Penampang, Papar, Putatan"),z("SBH08","Keningau, Tambunan, Nabawan, Pensiangan"),z("SBH09","Beaufort, Kuala Penyu, Sipitang, Tenom, Membakut")}),
        new State("Sarawak",new Zone[]{z("SWK01","Limbang, Lawas, Sundar, Trusan"),z("SWK02","Miri, Niah, Bekenu, Sibuti, Marudi"),z("SWK03","Bintulu, Pandan, Belaga, Tatau, Sebauh"),z("SWK04","Sibu, Mukah, Dalat, Kanowit, Kapit"),z("SWK05","Sarikei, Matu, Julau, Daro, Bintangor"),z("SWK06","Sri Aman, Betong, Lubok Antu, Saratok"),z("SWK07","Serian, Simunjan, Samarahan, Sebuyau"),z("SWK08","Kuching, Bau, Lundu, Sematan"),z("SWK09","Zon khas (Kampung Patarikan)")}),
        new State("Selangor",new Zone[]{z("SGR01","Gombak, Petaling, Sepang, Hulu Langat, Hulu Selangor, Shah Alam"),z("SGR02","Kuala Selangor, Sabak Bernam"),z("SGR03","Klang, Kuala Langat")}),
        new State("Terengganu",new Zone[]{z("TRG01","Kuala Terengganu, Marang, Kuala Nerus"),z("TRG02","Besut, Setiu"),z("TRG03","Hulu Terengganu"),z("TRG04","Dungun, Kemaman")}),
        new State("Wilayah Persekutuan",new Zone[]{z("WLY01","Kuala Lumpur, Putrajaya"),z("WLY02","Labuan")}),
    };
}
