package com.raviranjan.os.config;

import com.raviranjan.os.domain.entity.Profile;
import jakarta.persistence.Column;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression: profiles.profile_visibility was missing live because
 * ddl-auto=update cannot add a NOT NULL column without a DB default
 * to a populated table. The entity must carry the default, the
 * startup schema-ensure must add/backfill it, and V33 must exist.
 */
class ProfileVisibilityColumnTest {

    @Test
    void entityColumnDefinitionCarriesPublicDefault() throws Exception {
        Column column = Profile.class
                .getDeclaredField("profileVisibility")
                .getAnnotation(Column.class);
        assertTrue(column.columnDefinition().contains("DEFAULT 'PUBLIC'"),
                "ddl-auto needs the DB default to add the column live");
        assertTrue(column.columnDefinition().contains("NOT NULL"));
    }

    @Test
    void startupEnsureAndMigrationCoverTheColumn() throws Exception {
        String seeder = Files.readString(Path.of(
                "src/main/java/com/raviranjan/os/config/DatabaseSeeder.java"));
        assertTrue(seeder.contains(
                "ALTER TABLE profiles ADD COLUMN IF NOT EXISTS profile_visibility"
                        + " VARCHAR(20) NOT NULL DEFAULT 'PUBLIC'"));
        assertTrue(seeder.contains(
                "UPDATE profiles SET profile_visibility = 'PUBLIC'"));
        // Other V22-V32 added columns are ensured too.
        assertTrue(seeder.contains(
                "ALTER TABLE notifications ADD COLUMN IF NOT EXISTS actor_id"));
        assertTrue(seeder.contains(
                "ALTER TABLE business_portfolios ADD COLUMN IF NOT EXISTS organization_id"));

        String v33 = Files.readString(Path.of(
                "src/main/resources/db/migration/V33__fix_profile_visibility_column.sql"));
        assertTrue(v33.contains("ADD COLUMN IF NOT EXISTS profile_visibility"));
        assertTrue(v33.contains("DEFAULT 'PUBLIC'"));
    }
}
