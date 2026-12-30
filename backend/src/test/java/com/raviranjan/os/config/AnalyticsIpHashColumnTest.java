package com.raviranjan.os.config;

import com.raviranjan.os.domain.entity.AnalyticsEvent;
import jakarta.persistence.Column;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression: analytics beacon inserts failed live because V1 created
 * analytics_events.ip_hash NOT NULL, V24's DROP NOT NULL never ran
 * (Flyway disabled), and the beacon deliberately inserts ip_hash=NULL
 * (no IP stored, not even hashed). The startup schema-ensure must
 * relax the column on deploy, V34 must carry the same fix for manual
 * runs, and the entity must stay nullable.
 */
class AnalyticsIpHashColumnTest {

    @Test
    void entityIpHashIsNullable() throws Exception {
        Column column = AnalyticsEvent.class
                .getDeclaredField("ipHash")
                .getAnnotation(Column.class);
        assertEquals("ip_hash", column.name());
        assertTrue(column.nullable(), "beacon events store ip_hash = NULL");
    }

    @Test
    void startupEnsureRelaxesLiveNotNullColumnSoBeaconInsertSucceeds() throws Exception {
        try (Connection conn = DriverManager.getConnection(
                "jdbc:h2:mem:analytics_ip_hash;DB_CLOSE_DELAY=-1");
             Statement st = conn.createStatement()) {
            // Live schema as V1 left it (owner_id already present from V9).
            st.execute("CREATE TABLE analytics_events ("
                    + "id UUID PRIMARY KEY, event_type VARCHAR(100) NOT NULL,"
                    + " page_slug VARCHAR(255), referrer VARCHAR(500),"
                    + " ip_hash VARCHAR(64) NOT NULL, owner_id UUID,"
                    + " created_at TIMESTAMP WITH TIME ZONE NOT NULL)");

            String beaconInsert = "INSERT INTO analytics_events"
                    + " (id, event_type, page_slug, referrer, ip_hash, owner_id, created_at)"
                    + " VALUES ('" + UUID.randomUUID() + "', 'PAGE_VIEW', '/u/alice',"
                    + " NULL, NULL, NULL, CURRENT_TIMESTAMP)";

            // Before the fix this is the live failure.
            assertThrows(SQLException.class, () -> st.execute(beaconInsert));

            // The exact production startup-ensure statements, in order.
            st.execute(DatabaseSeeder.ANALYTICS_IP_HASH_ADD_COLUMN);
            st.execute(DatabaseSeeder.ANALYTICS_IP_HASH_DROP_NOT_NULL);
            st.execute(DatabaseSeeder.ANALYTICS_OWNER_ID_ADD_COLUMN);
            // Idempotent: a second boot must not fail.
            st.execute(DatabaseSeeder.ANALYTICS_IP_HASH_ADD_COLUMN);
            st.execute(DatabaseSeeder.ANALYTICS_IP_HASH_DROP_NOT_NULL);
            st.execute(DatabaseSeeder.ANALYTICS_OWNER_ID_ADD_COLUMN);

            st.execute(beaconInsert);
            try (var rs = st.executeQuery(
                    "SELECT ip_hash FROM analytics_events WHERE event_type = 'PAGE_VIEW'")) {
                assertTrue(rs.next());
                assertEquals(null, rs.getString(1),
                        "beacon row keeps ip_hash NULL (no IP, not even hashed)");
            }

            // Legacy hashed rows still insert unchanged.
            st.execute("INSERT INTO analytics_events"
                    + " (id, event_type, page_slug, ip_hash, created_at) VALUES ('"
                    + UUID.randomUUID() + "', 'PAGE_VIEW', '/u/alice', '"
                    + "a".repeat(64) + "', CURRENT_TIMESTAMP)");
        }
    }

    @Test
    void startupEnsureAndMigrationCoverTheFix() throws Exception {
        String seeder = Files.readString(Path.of(
                "src/main/java/com/raviranjan/os/config/DatabaseSeeder.java"));
        assertTrue(seeder.contains("ANALYTICS_IP_HASH_ADD_COLUMN,"));
        assertTrue(seeder.contains("ANALYTICS_IP_HASH_DROP_NOT_NULL,"));
        assertTrue(DatabaseSeeder.ANALYTICS_IP_HASH_DROP_NOT_NULL.contains(
                "ALTER TABLE analytics_events ALTER COLUMN ip_hash DROP NOT NULL"));

        String v34 = Files.readString(Path.of(
                "src/main/resources/db/migration/V34__fix_analytics_ip_hash_nullable.sql"));
        assertTrue(v34.contains(
                "ALTER TABLE analytics_events ADD COLUMN IF NOT EXISTS ip_hash VARCHAR(64)"));
        assertTrue(v34.contains(
                "ALTER TABLE analytics_events ALTER COLUMN ip_hash DROP NOT NULL"));
    }

    @Test
    void beaconStillStoresNoIpAtAll() throws Exception {
        String beacon = Files.readString(Path.of(
                "src/main/java/com/raviranjan/os/service/AnalyticsBeaconService.java"));
        assertTrue(beacon.contains("event.setIpHash(null)"));
        assertTrue(!beacon.contains("getRemoteAddr"));
        assertTrue(!beacon.contains("X-Forwarded-For"));
    }
}
