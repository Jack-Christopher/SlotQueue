package com.slotqueue.booking;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import com.slotqueue.waitlist.WaitlistEntry;
import com.slotqueue.waitlist.WaitlistEntryRepository;
import com.slotqueue.waitlist.WaitlistService;
import com.slotqueue.booking.PublicController;
import com.slotqueue.waitlist.ExpiryJob;
import io.micrometer.core.instrument.MeterRegistry;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@TestPropertySource(properties = {
    "slotqueue.seed-demo=false",
    "spring.flyway.enabled=true",
    "spring.flyway.locations=classpath:db/migration"
})
class HoldConcurrencyTest {

    @Autowired HoldService holdService;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired ReservationHoldRepository holdRepository;
    @Autowired WaitlistEntryRepository waitlistRepository;
    @Autowired WaitlistService waitlistService;
    @Autowired PublicController publicController;
    @Autowired MeterRegistry meterRegistry;
    @Autowired BookingRepository bookingRepository;

    private UUID tenantId;
    private UUID slotId;
    private String slug;

    @BeforeEach
    void seed() {
        TransactionTemplate commit = new TransactionTemplate(transactionManager);
        commit.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        commit.executeWithoutResult(status -> {
            tenantId = UUID.randomUUID();
            slug = "club-test-" + UUID.randomUUID().toString().substring(0, 8);
            jdbc.update("INSERT INTO tenants (id, slug, plan, timezone, created_at) VALUES (?, ?, 'PRO', 'America/Bogota', now())",
                    tenantId, slug);

            UUID locationId = UUID.randomUUID();
            jdbc.update("INSERT INTO locations (id, tenant_id, name, created_at) VALUES (?, ?, 'Sede prueba', now())",
                    locationId, tenantId);

            UUID resourceId = UUID.randomUUID();
            jdbc.update("INSERT INTO resources (id, tenant_id, location_id, sport, slot_minutes, weekly_schedule, active, created_at) " +
                            "VALUES (?, ?, ?, 'tennis', 60, '{}', true, now())",
                    resourceId, tenantId, locationId);

            slotId = UUID.randomUUID();
            jdbc.update("INSERT INTO time_slots (id, tenant_id, resource_id, starts_at, ends_at, version, created_at) " +
                            "VALUES (?, ?, ?, ?, now() + interval '60 minutes', 1, now())",
                    slotId, tenantId, resourceId, LocalDateTime.now().plusDays(1));
        });
    }

    @Test
    void exactlyOneHoldUnder50Threads() throws Exception {
        int n = 50;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch latch = new CountDownLatch(n);
        AtomicInteger holds = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        List<Integer> codes = new ArrayList<>(n);

        for (int i = 0; i < n; i++) {
            int idx = i;
            pool.submit(() -> {
                try {
                    HoldService.HoldOutcome o = holdService.hold(slug, "key-" + idx,
                            new HoldRequest(slotId, "user" + idx + "@mail.com"));
                    synchronized (codes) {
                        codes.add(o.code());
                    }
                    if (o.code() == 201) holds.incrementAndGet();
                    else if (o.code() == 409) conflicts.incrementAndGet();
                } finally {
                    latch.countDown();
                }
            });
        }
        assertThat(latch.await(30, TimeUnit.SECONDS)).isTrue();
        pool.shutdown();

        assertThat(holds.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(49);
        long active = jdbc.queryForObject(
                "SELECT count(*) FROM reservation_holds WHERE status='active' AND tenant_id = ?",
                Long.class, tenantId);
        assertThat(active).isEqualTo(1);
    }

    @Test
    void sameIdempotencyKeyProducesNoSecondHold() throws Exception {
        HoldService.HoldOutcome first = holdService.hold(slug, "idem-1",
                new HoldRequest(slotId, "a@mail.com"));
        assertThat(first.code()).isEqualTo(201);

        HoldService.HoldOutcome second = holdService.hold(slug, "idem-1",
                new HoldRequest(slotId, "a@mail.com"));
        assertThat(second.code()).isEqualTo(201);

        long active = jdbc.queryForObject(
                "SELECT count(*) FROM reservation_holds WHERE status='active' AND tenant_id = ?",
                Long.class, tenantId);
        assertThat(active).isEqualTo(1);
    }

    @Test
    void existingConfirmedBookingBlocksANewHold() {
        jdbc.update("INSERT INTO bookings (id, tenant_id, slot_id, status, email, confirmed_at) " +
                        "VALUES (?, ?, ?, 'confirmed', 'existing@mail.com', now())",
                UUID.randomUUID(), tenantId, slotId);

        HoldService.HoldOutcome outcome = holdService.hold(slug, "existing-booking",
                new HoldRequest(slotId, "new@mail.com"));

        assertThat(outcome.code()).isEqualTo(409);
    }

    @Test
    void starterHoldUsesThreeMinuteTTL() {
        jdbc.update("UPDATE tenants SET plan='STARTER', ttl_hold_minutes=NULL WHERE id=?", tenantId);

        HoldService.HoldOutcome outcome = holdService.hold(slug, "starter-ttl",
                new HoldRequest(slotId, "starter@mail.com"));

        assertThat(outcome.code()).isEqualTo(201);
        HoldResponse response = (HoldResponse) outcome.body();
        ReservationHold hold = holdRepository.findByHoldToken(response.holdToken()).orElseThrow();
        long ttlSeconds = java.time.Duration.between(java.time.Instant.now(), hold.getExpiresAt()).getSeconds();
        assertThat(ttlSeconds).isBetween(179L, 181L);
    }

    @Test
    void confirmationAtStarterLimitReturns402BeforeBooking() {
        jdbc.update("UPDATE tenants SET plan='STARTER', max_bookings_per_month=500 WHERE id=?", tenantId);
        jdbc.update("INSERT INTO monthly_counters (tenant_id, year_month, confirmed_bookings) " +
                        "VALUES (?, to_char(now() AT TIME ZONE 'America/Bogota', 'YYYY-MM'), 500) " +
                        "ON CONFLICT (tenant_id, year_month) DO UPDATE SET confirmed_bookings=500",
                tenantId);

        HoldService.HoldOutcome hold = holdService.hold(slug, "quota-hold",
                new HoldRequest(slotId, "quota@mail.com"));
        HoldResponse response = (HoldResponse) hold.body();

        HoldService.HoldOutcome confirmed = holdService.confirm(slug, "quota-confirm",
                response.holdToken());

        assertThat(confirmed.code()).isEqualTo(402);
        long bookings = jdbc.queryForObject(
                "SELECT count(*) FROM bookings WHERE tenant_id=? AND slot_id=?",
                Long.class, tenantId, slotId);
        assertThat(bookings).isZero();
    }

    @Test
    void tenantGucCannotSelectAnotherTenantSlot() {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID locationA = UUID.randomUUID();
        UUID locationB = UUID.randomUUID();
        UUID resourceA = UUID.randomUUID();
        UUID resourceB = UUID.randomUUID();
        UUID slotB = UUID.randomUUID();

        jdbc.update("INSERT INTO tenants (id, slug, plan, timezone, created_at) VALUES (?, ?, 'PRO', 'America/Bogota', now()), (?, ?, 'PRO', 'America/Bogota', now())",
                tenantA, "rls-a-" + UUID.randomUUID(), tenantB, "rls-b-" + UUID.randomUUID());
        jdbc.update("INSERT INTO locations (id, tenant_id, name, created_at) VALUES (?, ?, 'A', now()), (?, ?, 'B', now())",
                locationA, tenantA, locationB, tenantB);
        jdbc.update("INSERT INTO resources (id, tenant_id, location_id, sport, slot_minutes, weekly_schedule, active, created_at) VALUES (?, ?, ?, 'tennis', 60, '{}', true, now()), (?, ?, ?, 'tennis', 60, '{}', true, now())",
                resourceA, tenantA, locationA, resourceB, tenantB, locationB);
        jdbc.update("INSERT INTO time_slots (id, tenant_id, resource_id, starts_at, ends_at, version, created_at) VALUES (?, ?, ?, now()+interval '1 day', now()+interval '1 day 1 hour', 1, now())",
                slotB, tenantB, resourceB);

        jdbc.execute("SET ROLE slotqueue_api");
        jdbc.queryForObject("SELECT set_config('app.tenant_id', ?::text, false)", String.class, tenantA.toString());
        Integer visible = jdbc.queryForObject("SELECT count(*) FROM time_slots WHERE id=?", Integer.class, slotB);
        jdbc.execute("RESET ROLE");

        assertThat(visible).isZero();
    }

    @Test
    void expiredHoldPromotesHighestScoredEntryOnlyOnce() {
        HoldService.HoldOutcome holdOutcome = holdService.hold(slug, "expired-origin",
            new HoldRequest(slotId, "origin@mail.com"));
        assertThat(holdOutcome.code()).isEqualTo(201);

        WaitlistEntry first = new WaitlistEntry();
        first.setTenantId(tenantId);
        first.setSlotId(slotId);
        first.setEmail("first@mail.com");
        first.setPriorityScore(20);
        first.setStatus(WaitlistEntry.Status.waiting);
        first.setMemberTier("member");
        waitlistRepository.save(first);

        WaitlistEntry second = new WaitlistEntry();
        second.setTenantId(tenantId);
        second.setSlotId(slotId);
        second.setEmail("second@mail.com");
        second.setPriorityScore(10);
        second.setStatus(WaitlistEntry.Status.waiting);
        waitlistRepository.save(second);

        jdbc.update("UPDATE reservation_holds SET expires_at=now()-interval '1 second' " +
            "WHERE slot_id=? AND status='active'", slotId);

        ExpiryJob expiryJob = new ExpiryJob(jdbc, waitlistRepository, waitlistService, meterRegistry);
        expiryJob.run();

        WaitlistEntry promoted = waitlistRepository.findById(first.getId()).orElseThrow();
        WaitlistEntry stillWaiting = waitlistRepository.findById(second.getId()).orElseThrow();
        assertThat(promoted.getStatus()).isEqualTo(WaitlistEntry.Status.promoted);
        assertThat(stillWaiting.getStatus()).isEqualTo(WaitlistEntry.Status.waiting);
        assertThat(holdRepository.findActiveByEmail("first@mail.com", tenantId)).isPresent();
        assertThat(holdRepository.findActiveByEmail("origin@mail.com", tenantId)).isEmpty();
    }

    @Test
    void poolAvailabilityUsesFortyFiveMinuteCuts() {
        UUID locationId = jdbc.queryForObject("SELECT location_id FROM resources WHERE tenant_id=? LIMIT 1",
            UUID.class, tenantId);
        UUID poolResourceId = UUID.randomUUID();
        UUID poolSlotId = UUID.randomUUID();
        jdbc.update("INSERT INTO resources (id, tenant_id, location_id, sport, slot_minutes, weekly_schedule, active, created_at) " +
            "VALUES (?, ?, ?, 'pool', 45, '{}', true, now())",
            poolResourceId, tenantId, locationId);
        jdbc.update("INSERT INTO time_slots (id, tenant_id, resource_id, starts_at, ends_at, version, created_at) " +
            "VALUES (?, ?, ?, now()+interval '1 day', now()+interval '1 day 45 minutes', 1, now())",
            poolSlotId, tenantId, poolResourceId);

        jdbc.queryForObject("SELECT set_config('app.tenant_id', ?::text, true)",
            String.class, tenantId.toString());
        var response = publicController.availability(slug, locationId, "pool", poolResourceId,
            java.time.LocalDateTime.now().minusDays(1).toString(),
            java.time.LocalDateTime.now().plusDays(3).toString());

        assertThat(response.getBody()).isNotEmpty();
        Map<String,Object> poolSlot = response.getBody().stream()
            .filter(row -> poolSlotId.toString().equals(row.get("id").toString()))
            .findFirst().orElseThrow();
        java.time.LocalDateTime start = java.time.LocalDateTime.parse(poolSlot.get("startsAt").toString());
        java.time.LocalDateTime end = java.time.LocalDateTime.parse(poolSlot.get("endsAt").toString());
        assertThat(java.time.Duration.between(start, end).toMinutes()).isEqualTo(45);
    }

    @Test
    void cancellingConfirmedBookingPromotesWaitlistEntry() {
        UUID bookingId = UUID.randomUUID();
        jdbc.update("INSERT INTO bookings (id, tenant_id, slot_id, status, email, confirmed_at) " +
            "VALUES (?, ?, ?, 'confirmed', 'cancelled@mail.com', now())",
            bookingId, tenantId, slotId);

        WaitlistEntry entry = new WaitlistEntry();
        entry.setTenantId(tenantId);
        entry.setSlotId(slotId);
        entry.setEmail("waiting@mail.com");
        entry.setStatus(WaitlistEntry.Status.waiting);
        waitlistRepository.save(entry);

        HoldService.HoldOutcome outcome = holdService.cancelBooking(slug, bookingId);

        assertThat(outcome.code()).isEqualTo(200);
        assertThat(bookingRepository.findById(bookingId).orElseThrow().getStatus())
            .isEqualTo(Booking.Status.cancelled);
        assertThat(holdRepository.findActiveByEmail("waiting@mail.com", tenantId)).isPresent();
    }
}
