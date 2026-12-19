package learnclass;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

final class PasswordHash {
    private PasswordHash() { }

    static boolean verify(String password, String encoded) {
        if (password == null || encoded == null) { return false; }
        PBEKeySpec spec = null;
        try {
            String[] parts = encoded.split("\\$", -1);
            if (parts.length != 4 || !"pbkdf2_sha256".equals(parts[0])) { return false; }
            int iterations = Integer.parseInt(parts[1]);
            byte[] salt = Base64.getDecoder().decode(parts[2]);
            byte[] expected = Base64.getDecoder().decode(parts[3]);
            if (iterations < 10000 || iterations > 1000000 || salt.length < 16
                    || salt.length > 64 || expected.length != 32) { return false; }
            spec = new PBEKeySpec(password.toCharArray(), salt, iterations, expected.length * 8);
            byte[] actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return MessageDigest.isEqual(expected, actual);
        } catch (IllegalArgumentException | GeneralSecurityException error) {
            return false;
        } finally {
            if (spec != null) { spec.clearPassword(); }
        }
    }
}
