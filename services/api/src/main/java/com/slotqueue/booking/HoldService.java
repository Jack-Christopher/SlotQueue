package com.slotqueue.booking;

import com.slotqueue.tenant.Tenant;
import com.slotqueue.tenant.TenantQuota;
import com.slotqueue.tenant.TenantRepository;
import com.slotqueue.observability.OutboundEvent;
import com.slotqueue.observability.OutboundEventRepository;
import com.slotqueue.billing.MonthlyCounter;
import com.slotqueue.billing.MonthlyCounterId;
import com.slotqueue.billing.MonthlyCounterRepository;
import com.slotqueue.catalog.TimeSlot;
import com.slotqueue.catalog.TimeSlotRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import com.slotqueue.waitlist.WaitlistEntry;
import com.slotqueue.waitlist.WaitlistEntryRepository;

@Service
public class HoldService {

    private final TenantRepository tenantRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final ReservationHoldRepository holdRepository;
    private final BookingRepository bookingRepository;
    private final ProcessedCommandRepository commandRepository;
    private final MonthlyCounterRepository counterRepository;
    private final TenantQuota quota;
    private final JdbcTemplate jdbc;
    private final RedisCache redis;
    private final com.fasterxml.jackson.databind.ObjectMapper om;
    private final OutboundEventRepository outboundEvents;
    private final Counter holdsCreated;
    private final Counter bookingConflicts;
    private final Counter bookingsConfirmed;
    private final Counter quotaRejected;
    private final WaitlistEntryRepository waitlistEntryRepository;

    public HoldService(TenantRepository tenantRepository,
                       TimeSlotRepository timeSlotRepository,
                       ReservationHoldRepository holdRepository,
                       BookingRepository bookingRepository,
                       ProcessedCommandRepository commandRepository,
                       MonthlyCounterRepository counterRepository,
                       TenantQuota quota,
                       JdbcTemplate jdbc,
                       RedisCache redis,
                       com.fasterxml.jackson.databind.ObjectMapper om,
                       OutboundEventRepository outboundEvents,
                       MeterRegistry meterRegistry,
                       WaitlistEntryRepository waitlistEntryRepository) {
        this.tenantRepository = tenantRepository;
        this.timeSlotRepository = timeSlotRepository;
        this.holdRepository = holdRepository;
        this.bookingRepository = bookingRepository;
        this.commandRepository = commandRepository;
        this.counterRepository = counterRepository;
        this.quota = quota;
        this.jdbc = jdbc;
        this.redis = redis;
        this.om = om;
        this.outboundEvents = outboundEvents;
        this.holdsCreated = meterRegistry.counter("slotqueue_holds_created_total");
        this.bookingConflicts = meterRegistry.counter("slotqueue_booking_conflicts_total");
        this.bookingsConfirmed = meterRegistry.counter("slotqueue_bookings_confirmed_total");
        this.quotaRejected = meterRegistry.counter("slotqueue_quota_rejected_total");
        this.waitlistEntryRepository = waitlistEntryRepository;
    }

    public record HoldOutcome(int code, Object body) {}

    @Transactional
    public HoldOutcome hold(String tenantSlug, String idempotencyKey, HoldRequest req) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return new HoldOutcome(400, Map.of("code", "MISSING_IDEMPOTENCY_KEY"));
        }

        Optional<ProcessedCommand> cached = commandRepository.findById_TenantIdAndId_IdempotencyKey(
                resolveTenant(tenantSlug).getId(), idempotencyKey);
        if (cached.isPresent()) {
            ProcessedCommand c = cached.get();
            return new HoldOutcome(c.getResponseCode(), parseBody(c.getResponseBody()));
        }

        Tenant tenant = resolveTenant(tenantSlug);
        UUID tenantId = tenant.getId();
        applyTenantGUC(tenantId);

        try {
            Map<String, Object> slot = jdbc.queryForMap(
                "SELECT id FROM time_slots WHERE id = ? FOR UPDATE", req.slotId());
            if (slot == null || slot.isEmpty()) {
                return new HoldOutcome(404, Map.of("code", "SLOT_NOT_FOUND"));
            }
        } catch (org.springframework.dao.EmptyResultDataAccessException e) {
            return new HoldOutcome(404, Map.of("code", "SLOT_NOT_FOUND"));
        }

        if (holdRepository.findActiveBySlot(req.slotId()).isPresent()) {
            return conflict("SLOT_OCCUPIED");
        }
        if (bookingRepository.findBySlotIdAndStatusNot(req.slotId(), Booking.Status.cancelled).isPresent()) {
            return conflict("SLOT_OCCUPIED");
        }
        if (holdRepository.findActiveByEmail(req.email(), tenantId).isPresent()) {
            return conflict("EMAIL_HOLD_ACTIVE");
        }

        Instant expiresAt = Instant.now().plusSeconds(tenant.ttlMinutes() * 60L);
        ReservationHold hold = new ReservationHold();
        hold.setTenantId(tenantId);
        hold.setSlotId(req.slotId());
        hold.setStatus(ReservationHold.Status.active);
        hold.setExpiresAt(expiresAt);
        hold.setHoldToken(UUID.randomUUID());
        hold.setEmail(req.email());
        hold.setIdempotencyKey(idempotencyKey);
        hold.setMemberTier(null);

        try {
            holdRepository.save(hold);
        } catch (DataIntegrityViolationException e) {
            return conflict("SLOT_OCCUPIED");
        }

        redis.setHold(hold.getHoldToken(), (int) (tenant.ttlMinutes() * 60L));

        HoldResponse resp = new HoldResponse(hold.getHoldToken(), expiresAt, "active");
        saveCommand(tenantId, idempotencyKey, 201, resp);
        holdsCreated.increment();
        return new HoldOutcome(201, resp);
    }

    @Transactional
    public HoldOutcome confirm(String tenantSlug, String idempotencyKey, UUID holdToken) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return new HoldOutcome(400, Map.of("code", "MISSING_IDEMPOTENCY_KEY"));
        }

        Tenant tenant = resolveTenant(tenantSlug);
        UUID tenantId = tenant.getId();
        applyTenantGUC(tenantId);

        Optional<ProcessedCommand> cached = commandRepository.findById_TenantIdAndId_IdempotencyKey(
                tenantId, idempotencyKey);
        if (cached.isPresent()) {
            ProcessedCommand c = cached.get();
            return new HoldOutcome(c.getResponseCode(), parseBody(c.getResponseBody()));
        }

        Optional<ReservationHold> holdOpt = holdRepository.findByHoldToken(holdToken);
        if (holdOpt.isEmpty()) {
            return new HoldOutcome(410, Map.of("code", "HOLD_NOT_FOUND"));
        }
        ReservationHold hold = holdOpt.get();
        if (!hold.getTenantId().equals(tenantId)) {
            return new HoldOutcome(410, Map.of("code", "HOLD_NOT_FOUND"));
        }
        if (hold.getStatus() != ReservationHold.Status.active) {
            return new HoldOutcome(410, Map.of("code", "HOLD_NOT_ACTIVE"));
        }
        if (hold.getExpiresAt().isBefore(Instant.now())) {
            return new HoldOutcome(410, Map.of("code", "HOLD_EXPIRED"));
        }

        String yearMonth = yearMonthForSlot(tenant, hold.getSlotId());
        int confirmedThisMonth = counterRepository
            .findByTenantIdAndYearMonth(tenantId, yearMonth)
            .map(MonthlyCounter::getConfirmedBookings)
            .orElse(0);
        try {
            quota.checkBooking(tenant, confirmedThisMonth);
        } catch (QuotaExceededException e) {
            quotaRejected.increment();
            return new HoldOutcome(402, Map.of(
                "code", e.getCode(),
                "plan", e.getPlan(),
                "limit", e.getLimit(),
                "used", e.getUsed()
            ));
        }

        hold.setStatus(ReservationHold.Status.confirmed);
        holdRepository.save(hold);

        Booking booking = new Booking();
        booking.setTenantId(tenantId);
        booking.setSlotId(hold.getSlotId());
        booking.setStatus(Booking.Status.confirmed);
        booking.setEmail(hold.getEmail());
        bookingRepository.save(booking);

        incrementCounter(tenantId, yearMonthForSlot(tenant, hold.getSlotId()));

        OutboundEvent ev = new OutboundEvent();
        ev.setTenantId(tenantId);
        ev.setType("hold_confirmed");
        ev.setPayload("{\"holdToken\":\"" + hold.getHoldToken() +
            "\",\"slotId\":\"" + hold.getSlotId() + "\",\"email\":\"" + hold.getEmail() + "\"}");
        outboundEvents.save(ev);
        bookingsConfirmed.increment();

        HoldResponse resp = new HoldResponse(hold.getHoldToken(), hold.getExpiresAt(), "confirmed");
        saveCommand(tenantId, idempotencyKey, 200, resp);
        return new HoldOutcome(200, resp);
    }

    @Transactional
    public HoldOutcome release(String tenantSlug, UUID holdToken) {
        Tenant tenant = resolveTenant(tenantSlug);
        applyTenantGUC(tenant.getId());
        Optional<ReservationHold> holdOpt = holdRepository.findByHoldToken(holdToken);
        if (holdOpt.isEmpty() || !holdOpt.get().getTenantId().equals(tenant.getId())) {
            return new HoldOutcome(404, Map.of("code", "HOLD_NOT_FOUND"));
        }
        ReservationHold hold = holdOpt.get();
        if (hold.getStatus() == ReservationHold.Status.active) {
            hold.setStatus(ReservationHold.Status.released);
            holdRepository.save(hold);
            redis.deleteHold(hold.getHoldToken());
        }
        return new HoldOutcome(200, Map.of("code", "RELEASED"));
    }

    @Transactional
    public HoldOutcome cancelBooking(String tenantSlug, UUID bookingId) {
        Tenant tenant = resolveTenant(tenantSlug);
        applyTenantGUC(tenant.getId());
        Optional<Booking> bookingOpt = bookingRepository.findById(bookingId);
        if (bookingOpt.isEmpty()) {
            return new HoldOutcome(404, Map.of("code", "BOOKING_NOT_FOUND"));
        }
        Booking booking = bookingOpt.get();
        if (!booking.getTenantId().equals(tenant.getId())) {
            return new HoldOutcome(404, Map.of("code", "BOOKING_NOT_FOUND"));
        }
        if (booking.getStatus() == Booking.Status.cancelled) {
            return new HoldOutcome(200, Map.of("code", "CANCELLED"));
        }
        booking.setStatus(Booking.Status.cancelled);
        bookingRepository.save(booking);

        List<WaitlistEntry> waiting = waitlistEntryRepository
            .findByTenantIdAndStatus(tenant.getId(), WaitlistEntry.Status.waiting)
            .stream()
            .filter(entry -> booking.getSlotId().equals(entry.getSlotId()))
            .sorted(java.util.Comparator
                .comparingInt(WaitlistEntry::getPriorityScore).reversed()
                .thenComparing(WaitlistEntry::getCreatedAt))
            .toList();
        if (!waiting.isEmpty()) {
            WaitlistEntry entry = waiting.get(0);
            createPromotedHold(tenant.getId(), booking.getSlotId(),
                entry.getEmail(), tenant.ttlMinutes(), entry.getMemberTier());
            entry.setStatus(WaitlistEntry.Status.promoted);
            entry.setPromotedAt(Instant.now());
            waitlistEntryRepository.save(entry);
        }
        return new HoldOutcome(200, Map.of("code", "CANCELLED"));
    }

    @Transactional
    public ReservationHold createPromotedHold(UUID tenantId, UUID slotId, String email, int ttlMinutes, String memberTier) {
        applyTenantGUC(tenantId);
        ReservationHold hold = new ReservationHold();
        hold.setTenantId(tenantId);
        hold.setSlotId(slotId);
        hold.setStatus(ReservationHold.Status.active);
        hold.setExpiresAt(Instant.now().plusSeconds((long) ttlMinutes * 60));
        hold.setHoldToken(UUID.randomUUID());
        hold.setEmail(email);
        hold.setIdempotencyKey("promoted-" + UUID.randomUUID());
        hold.setMemberTier(memberTier);
        return holdRepository.save(hold);
    }

    private void incrementCounter(UUID tenantId, String ym) {
        Optional<MonthlyCounter> cur = counterRepository.findByTenantIdAndYearMonth(tenantId, ym);
        MonthlyCounter c = cur.orElseGet(() -> {
            MonthlyCounter nc = new MonthlyCounter();
            nc.setId(new MonthlyCounterId(tenantId, ym));
            return nc;
        });
        c.setConfirmedBookings(c.getConfirmedBookings() + 1);
        counterRepository.save(c);
    }

    private String yearMonthForSlot(Tenant tenant, UUID slotId) {
        TimeSlot slot = timeSlotRepository.findById(slotId).orElseThrow();
        return DateTimeFormatter.ofPattern("yyyy-MM")
            .withZone(tenant.zoneId())
            .format(slot.getStartsAt().atZone(tenant.zoneId()));
    }

    private Tenant resolveTenant(String slug) {
        return tenantRepository.findBySlug(slug)
            .orElseThrow(() -> new IllegalArgumentException("unknown tenant"));
    }

    private void applyTenantGUC(UUID tenantId) {
        jdbc.queryForObject("SELECT set_config('app.tenant_id', ?::text, true)", String.class, tenantId.toString());
    }

    private HoldOutcome conflict(String code) {
        bookingConflicts.increment();
        return new HoldOutcome(409, Map.of("code", code));
    }

    @SuppressWarnings("unchecked")
    private Object parseBody(String body) {
        try {
            return om.readValue(body, Map.class);
        } catch (Exception e) {
            return body;
        }
    }

    private void saveCommand(UUID tenantId, String key, int code, Object body) {
        try {
            ProcessedCommand pc = new ProcessedCommand();
            pc.setId(new ProcessedCommandId(tenantId, key));
            pc.setResponseCode(code);
            pc.setResponseBody(om.writeValueAsString(body));
            commandRepository.save(pc);
        } catch (Exception e) {
            throw new IllegalStateException("saveCommand failed for key=" + key, e);
        }
    }
}
