package dev.shelbyplus.tv;

import java.util.*;
public final class Quiz {
    public record Question(String text, String[] answers, int correct) {}
    public static List<Question> questions(int age) {
        List<Question> q = new ArrayList<>();
        if (age <= 7) {
            q.add(new Question("2 + 3 = ?", new String[]{"4", "5", "6"},1));
            q.add(new Question("Sebelum makan, kita mulakan dengan…", new String[]{"Bismillah", "Selamat malam", "Jumpa lagi"},0));
            q.add(new Question("Apakah maksud 'cat'?", new String[]{"Ikan", "Burung", "Kucing"},2));
        } else {
            q.add(new Question("7 × 4 = ?", new String[]{"21", "28", "32"},1));
            q.add(new Question("Selepas menerima bantuan, kita ucapkan…", new String[]{"Terima kasih", "Diam", "Cepat lagi"},0));
            q.add(new Question("Apakah maksud 'honest'?", new String[]{"Marah", "Letih", "Jujur"},2));
        }
        Collections.shuffle(q); return q;
    }
}
