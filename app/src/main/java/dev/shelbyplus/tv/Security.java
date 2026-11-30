package dev.shelbyplus.tv;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class Security {
    private static final SecureRandom RANDOM = new SecureRandom();
    public static String token() { byte[] b=new byte[32]; RANDOM.nextBytes(b); return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }
    public static String salt() { byte[] b=new byte[16]; RANDOM.nextBytes(b); return Base64.getEncoder().encodeToString(b); }
    public static String hash(String s) {
        try { return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8))); }
        catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    public static String pin(String pin, String salt) {
        try {
            PBEKeySpec spec=new PBEKeySpec(pin.toCharArray(),Base64.getDecoder().decode(salt),120000,256);
            try { return Base64.getEncoder().encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded()); }
            finally { spec.clearPassword(); }
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    public static boolean same(String a,String b) { return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8),b.getBytes(StandardCharsets.UTF_8)); }
    public static String code() { return String.format(java.util.Locale.ROOT,"%06d",RANDOM.nextInt(1000000)); }
}
