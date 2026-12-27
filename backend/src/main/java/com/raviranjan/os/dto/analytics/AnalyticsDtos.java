package com.raviranjan.os.dto.analytics;

import java.util.List;

/** Phase 8 analytics payloads. All values are computed from real rows. */
public final class AnalyticsDtos {
    private AnalyticsDtos() {}

    public record DayPoint(String date, long views, long uniqueVisitors) {}

    public record ReferrerPoint(String referrer, long views) {}

    /**
     * Owner portfolio analytics. {@code uniqueVisitors} counts distinct
     * {@code ip_hash} values (SHA-256 of the visitor IP; raw IPs are never
     * stored). {@code series} has one entry per UTC day in the window,
     * zero-filled. {@code topReferrers} excludes blank referrers.
     */
    public record MeAnalyticsDto(int days, long totalViews, long uniqueVisitors,
                                 List<DayPoint> series, List<ReferrerPoint> topReferrers) {}

    public record SuperAdminOverviewDto(long totalUsers, long activeUsers,
                                        long publishedPortfolios, long totalTransactions,
                                        long paidTransactions, long totalEntitlements,
                                        long aiCallsLast30Days) {}
}
