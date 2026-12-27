package com.raviranjan.os.security;

import com.raviranjan.os.exception.BadRequestException;

import java.util.Set;
import java.util.regex.Pattern;

/** Username rules for /u/{username}: 3-30 chars, [a-z0-9_], reserved blocked. */
public final class UsernamePolicy {
    private static final Pattern PATTERN = Pattern.compile("^[a-z0-9_]{3,30}$");
    private static final Set<String> RESERVED = Set.of(
            "admin", "administrator", "api", "login", "signup", "sign-up", "register",
            "dashboard", "super-admin", "superadmin", "u", "www", "support", "help",
            "about", "pricing", "templates", "settings", "profile", "me", "auth",
            "logout", "forgot-password", "reset-password", "verify-email",
            "shilp", "root", "system", "null", "undefined", "static", "assets",
            "public", "app", "blog", "terms", "privacy", "contact", "billing");
    private UsernamePolicy() {}

    /** Returns the normalized (lower-cased) username or throws BadRequest. */
    public static String validateAndNormalize(String raw) {
        if (raw == null) throw new BadRequestException("Username is required");
        String username = raw.trim().toLowerCase();
        if (!PATTERN.matcher(username).matches()) {
            throw new BadRequestException(
                    "Username must be 3-30 characters: lowercase letters, numbers and underscores only");
        }
        if (RESERVED.contains(username)) {
            throw new BadRequestException("That username is reserved");
        }
        return username;
    }
}
