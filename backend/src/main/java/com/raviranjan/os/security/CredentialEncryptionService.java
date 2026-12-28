package com.raviranjan.os.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Base64;

@Service
public class CredentialEncryptionService {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int TAG_LENGTH_BIT = 128;
    private static final int IV_LENGTH_BYTE = 12;
    private static final int SALT_LENGTH_BYTE = 16;
    private static final int ITERATION_COUNT = 65536;
    private static final int KEY_LENGTH = 256;

    private final String masterSecret;

    public CredentialEncryptionService(@Value("${app.jwt.secret:}") String masterSecret,
                                       org.springframework.core.env.Environment environment) {
        // Shares the JWT secret today; no fallback value. Rotating JWT_SECRET
        // makes previously stored integration credentials undecryptable, so
        // re-connect integrations after a rotation (see docs/SECURITY_ARCHITECTURE.md).
        this.masterSecret = SecretPolicy.resolve(masterSecret, environment,
                "app.jwt.secret (JWT_SECRET, also used for integration credential encryption)");
    }

    public String encrypt(String plainText) {
        if (plainText == null || plainText.isEmpty()) return null;
        try {
            byte[] salt = new byte[SALT_LENGTH_BYTE];
            new SecureRandom().nextBytes(salt);

            byte[] iv = new byte[IV_LENGTH_BYTE];
            new SecureRandom().nextBytes(iv);

            SecretKey key = deriveKey(salt);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BIT, iv));

            byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

            // Packed format: salt (16) + iv (12) + ciphertext
            byte[] combined = new byte[salt.length + iv.length + cipherText.length];
            System.arraycopy(salt, 0, combined, 0, salt.length);
            System.arraycopy(iv, 0, combined, salt.length, iv.length);
            System.arraycopy(cipherText, 0, combined, salt.length + iv.length, cipherText.length);

            return Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new RuntimeException("Encryption failure for integration credentials", e);
        }
    }

    public String decrypt(String cipherTextBase64) {
        if (cipherTextBase64 == null || cipherTextBase64.isEmpty()) return null;
        try {
            byte[] combined = Base64.getDecoder().decode(cipherTextBase64);

            byte[] salt = new byte[SALT_LENGTH_BYTE];
            byte[] iv = new byte[IV_LENGTH_BYTE];
            int cipherTextLen = combined.length - salt.length - iv.length;
            byte[] cipherText = new byte[cipherTextLen];

            System.arraycopy(combined, 0, salt, 0, salt.length);
            System.arraycopy(combined, salt.length, iv, 0, iv.length);
            System.arraycopy(combined, salt.length + iv.length, cipherText, 0, cipherTextLen);

            SecretKey key = deriveKey(salt);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BIT, iv));

            byte[] plainTextBytes = cipher.doFinal(cipherText);
            return new String(plainTextBytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new RuntimeException("Decryption failure for integration credentials", e);
        }
    }

    /** Prefix marking values encrypted with {@link #encryptMarked}. */
    public static final String ENCRYPTED_PREFIX = "enc:v1:";

    /** Encrypt with a marker so readers can tell ciphertext from legacy plaintext. */
    public String encryptMarked(String plainText) {
        return plainText == null || plainText.isEmpty()
                ? plainText : ENCRYPTED_PREFIX + encrypt(plainText);
    }

    /** Decrypt marked values; unmarked legacy plaintext passes through. */
    public String decryptMarked(String value) {
        if (value == null || !value.startsWith(ENCRYPTED_PREFIX)) return value;
        return decrypt(value.substring(ENCRYPTED_PREFIX.length()));
    }

    private SecretKey deriveKey(byte[] salt) throws Exception {
        KeySpec spec = new PBEKeySpec(masterSecret.toCharArray(), salt, ITERATION_COUNT, KEY_LENGTH);
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] keyBytes = factory.generateSecret(spec).getEncoded();
        return new SecretKeySpec(keyBytes, "AES");
    }
}
