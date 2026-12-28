package com.raviranjan.os.integration.stats;

import com.fasterxml.jackson.databind.JsonNode;
import com.raviranjan.os.domain.enums.ProviderType;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * One platform's per-user public stats fetcher (Phase 23). Stateless:
 * the username is a parameter, nothing is shared between users
 * (unlike the legacy platform-singleton providers). Empty result =
 * fetch/parse failure or unknown user; the caller then serves stale
 * cache or hides the provider. Never returns invented numbers.
 */
public interface StatsFetcher {

    ProviderType provider();

    Optional<JsonNode> fetch(String username);

    /** URL-encode one path segment (usernames come from user input). */
    static String encodeSegment(String value) {
        try {
            return URLEncoder.encode(value.trim(), StandardCharsets.UTF_8.name())
                    .replace("+", "%20").replace("*", "%2A");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
