package com.slotqueue.waitlist;

import com.slotqueue.booking.HoldService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

@Component
@ConditionalOnProperty(name = "slotqueue.scheduler-enabled", havingValue = "true")
public class ExpiryJob {

    private final JdbcTemplate jdbc;
    private final WaitlistEntryRepository waitlistRepository;
    private final WaitlistService waitlistService;
    private final Counter expiredHolds;
    private final AtomicLong lagSeconds = new AtomicLong();
    private final AtomicLong overlapViolations = new AtomicLong();
    private final AtomicLong holdsActive = new AtomicLong();
    private final AtomicLong waitlistAccepted = new AtomicLong();
    private final AtomicLong occupancyRatio = new AtomicLong();
    private final AtomicLong dbPoolPending = new AtomicLong();

    public ExpiryJob(JdbcTemplate jdbc,
                     WaitlistEntryRepository waitlistRepository,
                     WaitlistService waitlistService,
                     MeterRegistry meterRegistry) {
        this.jdbc = jdbc;
        this.waitlistRepository = waitlistRepository;
        this.waitlistService = waitlistService;
        this.expiredHolds = meterRegistry.counter("slotqueue_holds_expired_total");
        meterRegistry.gauge("slotqueue_expiry_job_lag_seconds", lagSeconds, AtomicLong::get);
        meterRegistry.gauge("slotqueue_overlap_violations", overlapViolations, AtomicLong::get);
        meterRegistry.gauge("slotqueue_holds_active", holdsActive, AtomicLong::get);
        meterRegistry.gauge("slotqueue_waitlist_accepted_total", waitlistAccepted, AtomicLong::get);
        meterRegistry.gauge("slotqueue_occupancy_ratio", occupancyRatio, AtomicLong::get);
        meterRegistry.gauge("slotqueue_db_pool_pending", dbPoolPending, AtomicLong::get);
    }

    @Scheduled(fixedDelayString = "${slotqueue.expiry-job-interval-ms:10000}")
    @Transactional
    public void run() {
        Instant now = Instant.now();
        List<Map<String, Object>> expired =
            jdbc.queryForList("UPDATE reservation_holds SET status='expired' WHERE status='active' AND expires_at < ? RETURNING slot_id, tenant_id",
                Timestamp.from(now));

        for (Map<String, Object> row : expired) {
            expiredHolds.increment();
            UUID slotId = UUID.fromString(row.get("slot_id").toString());
            UUID tenantId = UUID.fromString(row.get("tenant_id").toString());
            waitlistService.promoteForSlot(tenantId, slotId);
        }

        List<Map<String,Object>> oldest = jdbc.queryForList(
            "SELECT EXTRACT(EPOCH FROM (now() - expires_at)) AS lag FROM reservation_holds " +
            "WHERE status='active' AND expires_at < now() ORDER BY expires_at ASC LIMIT 1");
        lagSeconds.set(oldest.isEmpty() ? 0L : Math.max(0L, ((Number) oldest.get(0).get("lag")).longValue()));

        holdsActive.set(jdbc.queryForObject(
            "SELECT count(*) FROM reservation_holds WHERE status='active'", Long.class));
        overlapViolations.set(jdbc.queryForObject(
            "SELECT count(*) FROM (" +
            "SELECT b1.id FROM bookings b1 JOIN time_slots s1 ON s1.id=b1.slot_id " +
            "JOIN bookings b2 ON b2.tenant_id=b1.tenant_id AND b2.id>b1.id AND b2.status='confirmed' " +
            "JOIN time_slots s2 ON s2.id=b2.slot_id " +
            "WHERE b1.status='confirmed' AND s1.resource_id=s2.resource_id " +
            "AND s1.starts_at < s2.ends_at AND s2.starts_at < s1.ends_at" +
            ") overlap_rows", Long.class));
        waitlistAccepted.set(jdbc.queryForObject(
            "SELECT count(*) FROM waitlist_entries WHERE status='promoted'", Long.class));
        occupancyRatio.set(jdbc.queryForObject(
            "SELECT CASE WHEN count(*)=0 THEN 0 ELSE (count(*) filter (where b.id is not null)*100/count(*)) END " +
            "FROM time_slots s LEFT JOIN bookings b ON b.slot_id=s.id AND b.status='confirmed'",
            Long.class));
    }
}
