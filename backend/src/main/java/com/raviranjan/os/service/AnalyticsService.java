package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.AnalyticsEvent;
import com.raviranjan.os.dto.analytics.AnalyticsDtos.DayPoint;
import com.raviranjan.os.dto.analytics.AnalyticsDtos.MeAnalyticsDto;
import com.raviranjan.os.dto.analytics.AnalyticsDtos.ReferrerPoint;
import com.raviranjan.os.repository.AnalyticsEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Owner portfolio analytics (Phase 8), computed from real
 * {@link AnalyticsEvent} PAGE_VIEW rows recorded by the public portfolio
 * engine. Unique visitors are distinct {@code ip_hash} values; referrers
 * are the recorded (truncated) referrer strings, blank ones excluded.
 * Days are UTC calendar days; the window is clamped to 1..365.
 */
@Service
public class AnalyticsService {

    static final int MAX_DAYS = 365;
    static final int TOP_REFERRERS = 10;

    private final AnalyticsEventRepository analyticsEventRepository;

    public AnalyticsService(AnalyticsEventRepository analyticsEventRepository) {
        this.analyticsEventRepository = analyticsEventRepository;
    }

    @Transactional(readOnly = true)
    public MeAnalyticsDto myAnalytics(UUID ownerId, int requestedDays) {
        int days = Math.max(1, Math.min(MAX_DAYS, requestedDays));
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate firstDay = today.minusDays(days - 1L);
        Instant since = firstDay.atStartOfDay(ZoneOffset.UTC).toInstant();

        List<AnalyticsEvent> events = analyticsEventRepository
                .findByOwnerIdAndEventTypeAndCreatedAtGreaterThanEqualOrderByCreatedAtAsc(
                        ownerId, "PAGE_VIEW", since);

        Map<LocalDate, Long> viewsByDay = new HashMap<>();
        Map<LocalDate, Set<String>> visitorsByDay = new HashMap<>();
        Set<String> allVisitors = new HashSet<>();
        Map<String, Long> referrerViews = new HashMap<>();
        long totalViews = 0;

        for (AnalyticsEvent event : events) {
            LocalDate day = LocalDate.ofInstant(event.getCreatedAt(), ZoneOffset.UTC);
            if (day.isBefore(firstDay) || day.isAfter(today)) {
                continue;
            }
            totalViews++;
            viewsByDay.merge(day, 1L, Long::sum);
            if (event.getIpHash() != null && !event.getIpHash().isBlank()) {
                visitorsByDay.computeIfAbsent(day, d -> new HashSet<>()).add(event.getIpHash());
                allVisitors.add(event.getIpHash());
            }
            String referrer = event.getReferrer();
            if (referrer != null && !referrer.isBlank()) {
                referrerViews.merge(referrer.trim(), 1L, Long::sum);
            }
        }

        List<DayPoint> series = new ArrayList<>(days);
        for (int i = 0; i < days; i++) {
            LocalDate day = firstDay.plusDays(i);
            series.add(new DayPoint(day.toString(),
                    viewsByDay.getOrDefault(day, 0L),
                    visitorsByDay.getOrDefault(day, Set.of()).size()));
        }

        List<ReferrerPoint> topReferrers = referrerViews.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(TOP_REFERRERS)
                .map(e -> new ReferrerPoint(e.getKey(), e.getValue()))
                .toList();

        return new MeAnalyticsDto(days, totalViews, allVisitors.size(), series, topReferrers);
    }
}
