package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.HomepageSection;
import com.raviranjan.os.domain.entity.SiteSetting;
import com.raviranjan.os.dto.me.MePhase13Dtos.HomepageSectionDto;
import com.raviranjan.os.dto.me.MePhase13Dtos.HomepageSectionUpdate;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.repository.HomepageSectionRepository;
import com.raviranjan.os.repository.SiteSettingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Phase 13 owner-scoped homepage sections + site settings
 * ({@code /api/v1/me/homepage-sections}, {@code /api/v1/me/site-settings}).
 *
 * <p>Both legacy tables had a globally-unique key column
 * (homepage_sections.section_key, site_settings.setting_key) from the
 * single-user era. V18 replaces those with per-owner composite uniques,
 * but Flyway is disabled and the migration is applied manually, so the
 * code must work before it runs: owner rows store the key suffixed with
 * the owner id ({@code HERO#<ownerId>}, {@code siteTitle#<ownerId>}),
 * which can never collide with a legacy row or another owner under
 * either constraint. The API only ever exposes the canonical key.
 * After V18 the suffix is redundant but harmless; a future cleanup can
 * strip it in one UPDATE once every deployment has applied V18.
 */
@Service
@Transactional
public class MeSiteService {

    /** Legacy homepage section keys (V2 seed), with generic per-user titles. */
    static final List<String[]> DEFAULT_SECTIONS = List.of(
            new String[]{"HERO", "Hero", ""},
            new String[]{"PROFILE", "Profile", ""},
            new String[]{"PROJECTS", "Featured Projects", ""},
            new String[]{"ACTIVITY", "Developer Activity", ""},
            new String[]{"CODING", "Coding Journey", ""},
            new String[]{"CONTRIBUTIONS", "Contribution Stories", ""},
            new String[]{"RESEARCH", "Research", ""},
            new String[]{"LAB", "Engineering Lab", ""},
            new String[]{"WRITING", "Technical Writing", ""},
            new String[]{"CONTACT", "Get in Touch", ""});

    /** Allowed site-setting keys and their defaults. */
    static final Map<String, String> SETTING_DEFAULTS = new LinkedHashMap<>();
    static {
        SETTING_DEFAULTS.put("theme", "dark");
        SETTING_DEFAULTS.put("accent", "#38bdf8");
        SETTING_DEFAULTS.put("siteTitle", "");
        SETTING_DEFAULTS.put("siteDescription", "");
        // Phase 17: legacy resume-builder header overrides (admin_cms.html
        // "Interactive Resume Builder"); blank = fall back to profile data.
        SETTING_DEFAULTS.put("resumeFullName", "");
        SETTING_DEFAULTS.put("resumeHeadline", "");
        SETTING_DEFAULTS.put("resumeSummary", "");
        // Phase 21: opt-in only — email enters the snapshot solely when "true".
        SETTING_DEFAULTS.put("resumeShowEmail", "false");
    }

    /** Legacy/admin key spellings accepted on write, mapped to canonical. */
    private static final Map<String, String> SETTING_ALIASES = Map.of(
            "themeColor", "accent",
            "accentColor", "accent",
            "SITE_TITLE", "siteTitle",
            "SITE_DESCRIPTION", "siteDescription",
            "metaDescription", "siteDescription");

    private static final Pattern SECTION_KEY_PATTERN =
            Pattern.compile("^[A-Za-z0-9_-]{2,30}$");
    private static final Pattern ACCENT_PATTERN =
            Pattern.compile("^#[0-9a-fA-F]{6}$");

    private final HomepageSectionRepository sectionRepository;
    private final SiteSettingRepository settingRepository;

    public MeSiteService(HomepageSectionRepository sectionRepository,
                         SiteSettingRepository settingRepository) {
        this.sectionRepository = sectionRepository;
        this.settingRepository = settingRepository;
    }

    // ---------------------------------------------------------------
    // Homepage sections
    // ---------------------------------------------------------------

    /** Own sections in display order; defaults are seeded on first access. */
    public List<HomepageSectionDto> listSections(UUID ownerId) {
        return ensureSections(ownerId).stream().map(s -> toDto(ownerId, s)).toList();
    }

    /**
     * Upsert by canonical sectionKey: updates title/subtitle/order/
     * visibility of own rows, creates rows for new (valid) keys.
     * A client-supplied id is ignored — ownership comes from the JWT
     * and the key, so another user's row can never be touched.
     */
    public List<HomepageSectionDto> updateSections(UUID ownerId,
                                                   List<HomepageSectionUpdate> updates) {
        PortfolioContext.requireWritable(ownerId);
        if (updates == null || updates.isEmpty()) {
            throw new BadRequestException("Provide at least one section to update");
        }
        Map<String, HomepageSection> own = new LinkedHashMap<>();
        ensureSections(ownerId).forEach(s -> own.put(canonicalKey(ownerId, s.getSectionKey()), s));

        for (HomepageSectionUpdate update : updates) {
            String key = normalizeSectionKey(update.sectionKey());
            HomepageSection section = own.get(key);
            if (section == null) {
                section = new HomepageSection();
                section.setOwnerId(ownerId);
                PortfolioContext.stamp(ownerId, section);
                section.setSectionKey(storedKey(ownerId, key));
                section.setTitle(key);
                section.setDisplayOrder(own.size() + 1);
                section.setVisible(true);
                own.put(key, section);
            }
            if (update.title() != null && !update.title().isBlank()) {
                section.setTitle(update.title().trim());
            }
            if (update.subtitle() != null) {
                section.setSubtitle(update.subtitle().isBlank() ? null : update.subtitle().trim());
            }
            if (update.displayOrder() != null) {
                section.setDisplayOrder(update.displayOrder());
            }
            if (update.visible() != null) {
                section.setVisible(update.visible());
            }
            sectionRepository.save(section);
        }
        return listSections(ownerId);
    }

    /** Seed any missing default sections for this owner (idempotent). */
    private List<HomepageSection> ensureSections(UUID ownerId) {
        List<HomepageSection> own = new ArrayList<>(PortfolioContext.filter(ownerId,
                sectionRepository.findByOwnerIdOrderByDisplayOrderAscCreatedAtAsc(ownerId)));
        List<String> present = own.stream()
                .map(s -> canonicalKey(ownerId, s.getSectionKey())).toList();
        var scope = PortfolioContext.forOwner(ownerId);
        if (scope != null && scope.locked()) return own; // read-only: no seeding
        int order = 1;
        for (String[] def : DEFAULT_SECTIONS) {
            if (!present.contains(def[0])) {
                HomepageSection section = new HomepageSection();
                section.setOwnerId(ownerId);
                PortfolioContext.stamp(ownerId, section);
                section.setSectionKey(storedKey(ownerId, def[0]));
                section.setTitle(def[1]);
                section.setSubtitle(def[2].isEmpty() ? null : def[2]);
                section.setDisplayOrder(order);
                section.setVisible(true);
                own.add(sectionRepository.save(section));
            }
            order++;
        }
        own.sort((a, b) -> {
            int byOrder = Integer.compare(a.getDisplayOrder(), b.getDisplayOrder());
            return byOrder != 0 ? byOrder : a.getSectionKey().compareTo(b.getSectionKey());
        });
        return own;
    }

    private String normalizeSectionKey(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("sectionKey is required for every section");
        }
        // Tolerate a stored (suffixed) key being sent back.
        String key = raw.trim();
        int hash = key.indexOf('#');
        if (hash > 0) key = key.substring(0, hash);
        if (!SECTION_KEY_PATTERN.matcher(key).matches()) {
            throw new BadRequestException(
                    "sectionKey must be 2-30 characters: letters, numbers, '-' and '_'");
        }
        return key.toUpperCase(Locale.ROOT);
    }

    // ---------------------------------------------------------------
    // Site settings
    // ---------------------------------------------------------------

    /** Own settings as a key-value map, defaults filled in. */
    @Transactional(readOnly = true)
    public Map<String, String> getSettings(UUID ownerId) {
        Map<String, String> result = new LinkedHashMap<>(SETTING_DEFAULTS);
        for (SiteSetting setting : PortfolioContext.filter(ownerId, settingRepository.findByOwnerId(ownerId))) {
            String key = canonicalKey(ownerId, setting.getSettingKey());
            if (SETTING_DEFAULTS.containsKey(key) && setting.getSettingValue() != null) {
                result.put(key, setting.getSettingValue());
            }
        }
        return result;
    }

    /**
     * Upsert own settings. Only the allowed keys (plus legacy aliases)
     * are accepted; anything else is a 400 naming the allowed list, so
     * a user can never write platform settings like MAINTENANCE_MODE.
     */
    public Map<String, String> updateSettings(UUID ownerId, Map<String, String> updates) {
        PortfolioContext.requireWritable(ownerId);
        if (updates == null || updates.isEmpty()) {
            throw new BadRequestException("Provide at least one setting to update");
        }
        for (Map.Entry<String, String> entry : updates.entrySet()) {
            String key = canonicalSettingKey(entry.getKey());
            String value = entry.getValue() == null ? "" : entry.getValue().trim();
            validateSettingValue(key, value);
            if ("theme".equals(key)) value = value.toLowerCase(Locale.ROOT);
            String stored = storedKey(ownerId, key);
            SiteSetting setting = settingRepository
                    .findByOwnerIdAndSettingKey(ownerId, stored)
                    .orElseGet(() -> {
                        SiteSetting created = new SiteSetting();
                        created.setOwnerId(ownerId);
                        PortfolioContext.stamp(ownerId, created);
                        created.setSettingKey(stored);
                        created.setSettingGroup("USER");
                        created.setPublic(false);
                        return created;
                    });
            setting.setSettingValue(value);
            settingRepository.save(setting);
        }
        return getSettings(ownerId);
    }

    private String canonicalSettingKey(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("Setting key is required");
        }
        String key = raw.trim();
        int hash = key.indexOf('#');
        if (hash > 0) key = key.substring(0, hash);
        key = SETTING_ALIASES.getOrDefault(key, key);
        if (!SETTING_DEFAULTS.containsKey(key)) {
            throw new BadRequestException("Unknown setting '" + raw.trim()
                    + "'. Allowed settings: " + String.join(", ", SETTING_DEFAULTS.keySet()));
        }
        return key;
    }

    private void validateSettingValue(String key, String value) {
        int maxLength = "resumeSummary".equals(key) ? 2000 : 500;
        if (value.length() > maxLength) {
            throw new BadRequestException(
                    "Setting '" + key + "' must be at most " + maxLength + " characters");
        }
        switch (key) {
            case "theme" -> {
                if (!List.of("dark", "light", "system").contains(value.toLowerCase(Locale.ROOT))) {
                    throw new BadRequestException("theme must be one of: dark, light, system");
                }
            }
            case "accent" -> {
                if (!value.isEmpty() && !ACCENT_PATTERN.matcher(value).matches()) {
                    throw new BadRequestException("accent must be a hex colour like #38bdf8");
                }
            }
            default -> { /* free text, length-checked above */ }
        }
    }

    // ---------------------------------------------------------------
    // Stored-key suffixing (pre/post V18 safety, see class javadoc)
    // ---------------------------------------------------------------

    static String storedKey(UUID ownerId, String canonicalKey) {
        var scope = PortfolioContext.forOwner(ownerId);
        // Non-default portfolios get their own stored key so the legacy
        // per-owner unique index cannot collide across portfolios.
        if (scope != null && !scope.isDefault() && scope.portfolioId() != null) {
            return canonicalKey + "#" + ownerId + "#" + scope.portfolioId();
        }
        return canonicalKey + "#" + ownerId;
    }

    static String canonicalKey(UUID ownerId, String storedKey) {
        if (storedKey == null) return null;
        String marker = "#" + ownerId;
        int idx = storedKey.indexOf(marker);
        return idx > 0 ? storedKey.substring(0, idx) : storedKey;
    }

    private HomepageSectionDto toDto(UUID ownerId, HomepageSection section) {
        return new HomepageSectionDto(section.getId(),
                canonicalKey(ownerId, section.getSectionKey()),
                section.getTitle(), section.getSubtitle(),
                section.getDisplayOrder(), section.isVisible());
    }
}
