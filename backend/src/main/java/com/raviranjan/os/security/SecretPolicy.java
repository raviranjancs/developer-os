package com.raviranjan.os.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Set;

/**
 * Single place that decides whether a configured secret is usable.
 *
 * <p>Shilp Phase 1 security baseline: there is no default secret anywhere in
 * the codebase. Outside the {@code dev}/{@code test}/{@code local} profiles a
 * missing, weak, or previously-published secret fails startup. In dev/test an
 * ephemeral random secret is generated instead, so local runs work without
 * committing a credential; tokens and encrypted values simply do not survive
 * a restart.
 */
public final class SecretPolicy {

    private static final Logger log = LoggerFactory.getLogger(SecretPolicy.class);

    private static final Set<String> EPHEMERAL_PROFILES = Set.of("dev", "test", "local");

    /** Minimum accepted length for a configured secret. */
    static final int MIN_SECRET_LENGTH = 32;

    /**
     * SHA-256 of the JWT secret that used to be committed as a default in the
     * public raviranjan-os repository. Only the hash is kept, so the published
     * value itself is not re-committed; any deployment still using it is
     * treated as unconfigured and must rotate to a fresh secret.
     */
    private static final String PUBLISHED_DEFAULT_SHA256 =
            "3354cfcf65c7b2e6840ea6f880aede239750cb1d063950c4e8fd9fbf9ec73a32";

    private SecretPolicy() {
    }

    /**
     * Returns a usable secret for {@code purpose}, or throws outside
     * dev/test/local when the configured value is missing or weak.
     */
    public static String resolve(String configured, Environment environment, String purpose) {
        String secret = configured == null ? "" : configured.trim();
        if (isAcceptable(secret)) {
            return secret;
        }
        String problem = secret.isEmpty()
                ? "is not set"
                : "is too weak or is a previously published default value";
        if (ephemeralAllowed(environment)) {
            log.warn("SECURITY: {} {} — using an ephemeral random secret for this dev/test run. "
                    + "Set JWT_SECRET (e.g. `openssl rand -base64 48`) for anything persistent.", purpose, problem);
            byte[] bytes = new byte[48];
            new SecureRandom().nextBytes(bytes);
            return Base64.getEncoder().encodeToString(bytes);
        }
        throw new IllegalStateException(
                "SECURITY: " + purpose + " " + problem + ". Refusing to start. "
                        + "Set the JWT_SECRET environment variable to a long random value "
                        + "(e.g. `openssl rand -base64 48`) and restart.");
    }

    static boolean isAcceptable(String secret) {
        return secret != null
                && secret.length() >= MIN_SECRET_LENGTH
                && !PUBLISHED_DEFAULT_SHA256.equals(sha256Hex(secret));
    }

    private static boolean ephemeralAllowed(Environment environment) {
        if (environment == null) {
            return false;
        }
        for (String profile : environment.getActiveProfiles()) {
            if (EPHEMERAL_PROFILES.contains(profile.toLowerCase())) {
                return true;
            }
        }
        return false;
    }

    private static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            return "";
        }
    }
}
