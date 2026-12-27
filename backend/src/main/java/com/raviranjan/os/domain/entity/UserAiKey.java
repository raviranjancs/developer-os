package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * A user's own (BYOK) AI provider key (Phase 7). Only the AES-GCM
 * ciphertext (CredentialEncryptionService) and a masked hint are stored;
 * the raw key is never persisted or returned by the API.
 */
@Entity
@Table(name = "user_ai_keys")
public class UserAiKey extends BaseEntity {

    @Column(name = "user_id", nullable = false, unique = true)
    private UUID userId;

    @Column(nullable = false, length = 30)
    private String provider = "gemini";

    @Column(name = "encrypted_key", nullable = false, columnDefinition = "TEXT")
    private String encryptedKey;

    @Column(name = "masked_hint", nullable = false, length = 20)
    private String maskedHint;

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getEncryptedKey() { return encryptedKey; }
    public void setEncryptedKey(String encryptedKey) { this.encryptedKey = encryptedKey; }
    public String getMaskedHint() { return maskedHint; }
    public void setMaskedHint(String maskedHint) { this.maskedHint = maskedHint; }
}
