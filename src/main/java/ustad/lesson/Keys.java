package ustad.lesson;

import org.springframework.http.HttpStatus;

import ustad.UstadException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.HexFormat;

/** Makes and checks the two keys of a lesson: one to share, and one that only the tutor has. */
final class Keys {

    // No 0, O, 1, I or L, because people mix them up when they type a key.
    private static final String LETTERS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private Keys() {}

    /** Such as K7M4-92QX-T8WD. There are far too many of these to find one by guessing. */
    static String shareKey() {
        return letters(4) + "-" + letters(4) + "-" + letters(4);
    }

    static String tutorKey() {
        return letters(40);
    }

    /** Accepts small letters, spaces, and a key without its dashes. */
    static String tidy(String typed) {
        String plain = typed == null ? "" : typed.toUpperCase().replaceAll("[^A-Z0-9]", "");
        if (plain.length() != 12) {
            throw new UstadException(
                    HttpStatus.NOT_FOUND, "This key does not look right. It has 12 letters.");
        }
        return plain.substring(0, 4) + "-" + plain.substring(4, 8) + "-" + plain.substring(8);
    }

    static String fingerprint(String key) {
        try {
            byte[] hash =
                    MessageDigest.getInstance("SHA-256")
                            .digest(key.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java has SHA-256
        }
    }

    static boolean matches(String key, String fingerprint) {
        return key != null
                && MessageDigest.isEqual(
                        fingerprint(key).getBytes(StandardCharsets.US_ASCII),
                        fingerprint.getBytes(StandardCharsets.US_ASCII));
    }

    private static String letters(int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append(LETTERS.charAt(RANDOM.nextInt(LETTERS.length())));
        }
        return text.toString();
    }
}
