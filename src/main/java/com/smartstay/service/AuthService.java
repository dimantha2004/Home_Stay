package com.smartstay.service;

import com.smartstay.dao.AdminDao;
import com.smartstay.exception.ValidationException;
import com.smartstay.model.Administrator;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;

/** Administrator authentication using salted PBKDF2 password hashes. */
public class AuthService {

    private static final int ITERATIONS = 65_536;
    private static final int KEY_LENGTH_BITS = 256;

    private final AdminDao adminDao = new AdminDao();

    /** Returns the administrator if the credentials are correct. */
    public Administrator login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            throw new ValidationException("Please enter both username and password.");
        }
        Optional<Administrator> admin = adminDao.findByUsername(username.trim());
        if (admin.isPresent()) {
            String expected = admin.get().getPasswordHash();
            String actual = hashPassword(password, admin.get().getSalt());
            // constant-time comparison (avoids timing attacks)
            if (MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    actual.getBytes(StandardCharsets.UTF_8))) {
                return admin.get();
            }
        }
        throw new ValidationException("Invalid username or password.");
    }

    /** PBKDF2-HMAC-SHA256 of the password with the given hex salt, returned as hex. */
    public static String hashPassword(String password, String saltHex) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), HexFormat.of().parseHex(saltHex),
                    ITERATIONS, KEY_LENGTH_BITS);
            byte[] hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return HexFormat.of().formatHex(hash);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 is not available in this JVM", e);
        }
    }
}
