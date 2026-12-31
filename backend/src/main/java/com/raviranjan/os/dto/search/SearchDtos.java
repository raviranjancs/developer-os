package com.raviranjan.os.dto.search;

import java.time.Instant;
import java.util.UUID;

/** VEYRA Phase 5 public search payloads. */
public final class SearchDtos {
    private SearchDtos() {}

    /**
     * One unified result. {@code type} is PEOPLE, ORGANIZATIONS,
     * BUSINESSES, PROJECTS, POSTS or ARTICLES. {@code url} is the public
     * web path (people /u/{username}, orgs /org/{slug}, businesses
     * /b/{slug}, projects
     * /projects/{slug}, articles /articles/{slug}, posts /posts/{id}).
     * No email/phone or other private profile fields are ever included.
     */
    public record SearchResultDto(String type, UUID id, String title,
                                  String subtitle, String description,
                                  String url, String imageUrl,
                                  Instant createdAt) {}

    /** Lightweight typeahead suggestion (same visibility rules). */
    public record SearchSuggestionDto(String type, UUID id, String label,
                                      String subtitle, String url) {}
}
