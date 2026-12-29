package com.raviranjan.os.service.ai;

import com.raviranjan.os.exception.BadRequestException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.util.Locale;
import java.util.function.Function;

/**
 * SSRF guard for user-supplied CUSTOM provider base URLs (Phase 20).
 *
 * Rules: https only; no user-info, fragment or credentials; host must
 * not be localhost / *.local / *.internal; every DNS answer for the
 * host must be a public unicast address (loopback, RFC1918, link-local
 * incl. the 169.254.169.254 cloud metadata address, CGNAT, ULA,
 * documentation/benchmarking/reserved ranges are all refused).
 * Validation runs on save AND again immediately before each provider
 * call. Redirects are never followed by the HTTP client, so a public
 * URL cannot bounce the request to a private one.
 *
 * Residual risk (documented): DNS rebinding between this check and the
 * socket connect (TOCTOU) is not fully eliminated without IP pinning
 * with custom TLS SNI/hostname verification.
 */
@Component
public class SsrfGuard {

    private final Function<String, InetAddress[]> resolver;

    @Autowired
    public SsrfGuard() {
        this(host -> {
            try {
                return InetAddress.getAllByName(host);
            } catch (Exception e) {
                return new InetAddress[0];
            }
        });
    }

    /** Test constructor: inject a fake resolver. */
    public SsrfGuard(Function<String, InetAddress[]> resolver) {
        this.resolver = resolver;
    }

    /** Validate + normalize a CUSTOM base URL; returns it without trailing slash. */
    public String validateBaseUrl(String raw) {
        URI uri = parse(raw);
        String normalized = uri.toString();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    /** Full check (syntax + DNS) used before every outbound call. */
    public URI validateForCall(String raw) {
        return parse(raw);
    }

    private URI parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException(
                    "baseUrl is required for a CUSTOM provider (https OpenAI-compatible endpoint)");
        }
        String value = raw.trim();
        if (value.length() > 500) {
            throw new BadRequestException("baseUrl must be at most 500 characters");
        }
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("baseUrl must be a valid https URL");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new BadRequestException("baseUrl must use https");
        }
        if (uri.getUserInfo() != null || uri.getFragment() != null
                || uri.getQuery() != null) {
            throw new BadRequestException(
                    "baseUrl must not contain credentials, query or fragment");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new BadRequestException("baseUrl must contain a valid host");
        }
        String lowerHost = host.toLowerCase(Locale.ROOT);
        if (lowerHost.equals("localhost") || lowerHost.endsWith(".localhost")
                || lowerHost.endsWith(".local") || lowerHost.endsWith(".internal")
                || lowerHost.endsWith(".home") || lowerHost.endsWith(".lan")) {
            throw new BadRequestException("baseUrl host is not allowed");
        }
        InetAddress[] addresses = resolver.apply(host);
        if (addresses == null || addresses.length == 0) {
            throw new BadRequestException("baseUrl host could not be resolved");
        }
        for (InetAddress address : addresses) {
            if (!isPublicAddress(address)) {
                throw new BadRequestException("baseUrl host is not allowed");
            }
        }
        return uri;
    }

    static boolean isPublicAddress(InetAddress address) {
        if (address == null || address.isLoopbackAddress()
                || address.isSiteLocalAddress() || address.isLinkLocalAddress()
                || address.isAnyLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] b = address.getAddress();
        if (b.length == 4) {
            int a = b[0] & 0xFF, c = b[1] & 0xFF, d = b[2] & 0xFF;
            if (a == 0 || a == 127 || a >= 240) return false;          // this-net, loopback, reserved
            if (a == 10 || (a == 172 && c >= 16 && c <= 31)
                    || (a == 192 && c == 168)) return false;            // RFC1918
            if (a == 169 && c == 254) return false;                     // link-local / metadata
            if (a == 100 && c >= 64 && c <= 127) return false;          // CGNAT 100.64/10
            if (a == 192 && c == 0 && (d == 0 || d == 2)) return false; // 192.0.0.0/24, TEST-NET-1
            if (a == 198 && (c == 18 || c == 19)) return false;         // benchmarking 198.18/15
            if (a == 198 && c == 51 && d == 100) return false;          // TEST-NET-2
            if (a == 203 && c == 0 && d == 113) return false;           // TEST-NET-3
            return true;
        }
        if (b.length == 16) {
            int a = b[0] & 0xFF, c = b[1] & 0xFF;
            if ((a & 0xFE) == 0xFC) return false;                       // ULA fc00::/7
            if (a == 0xFE && (c & 0xC0) == 0x80) return false;          // link-local fe80::/10
            if (a == 0x20 && c == 0x01 && (b[2] & 0xFF) == 0x0D
                    && (b[3] & 0xFF) == 0xB8) return false;             // documentation 2001:db8::/32
            // IPv4-mapped ::ffff:a.b.c.d — check the embedded IPv4.
            boolean mapped = true;
            for (int i = 0; i < 10; i++) if (b[i] != 0) mapped = false;
            if (mapped && (b[10] & 0xFF) == 0xFF && (b[11] & 0xFF) == 0xFF) {
                try {
                    return isPublicAddress(InetAddress.getByAddress(
                            new byte[]{b[12], b[13], b[14], b[15]}));
                } catch (Exception e) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }
}
