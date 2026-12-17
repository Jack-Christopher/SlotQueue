package com.slotqueue.waitlist;

import com.slotqueue.booking.HoldService;
import com.slotqueue.booking.ReservationHold;
import com.slotqueue.booking.ReservationHoldRepository;
import com.slotqueue.catalog.Resource;
import com.slotqueue.catalog.ResourceRepository;
import com.slotqueue.catalog.TimeSlot;
import com.slotqueue.catalog.TimeSlotRepository;
import com.slotqueue.tenant.Tenant;
import com.slotqueue.tenant.TenantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import com.slotqueue.booking.BookingRepository;
import com.slotqueue.booking.Booking;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class WaitlistService {

    private final WaitlistEntryRepository waitlistRepository;
    private final PriorityRuleRepository ruleRepository;
    private final TimeSlotRepository slotRepository;
    private final ResourceRepository resourceRepository;
    private final TenantRepository tenantRepository;
    private final HoldService holdService;
    private final ReservationHoldRepository holdRepository;
    private final Counter promotions;
    private final BookingRepository bookingRepository;

    public WaitlistService(WaitlistEntryRepository waitlistRepository,
                           PriorityRuleRepository ruleRepository,
                           TimeSlotRepository slotRepository,
                           ResourceRepository resourceRepository,
                           TenantRepository tenantRepository,
                           HoldService holdService,
                           ReservationHoldRepository holdRepository,
                           BookingRepository bookingRepository,
                           MeterRegistry meterRegistry) {
        this.waitlistRepository = waitlistRepository;
        this.ruleRepository = ruleRepository;
        this.slotRepository = slotRepository;
        this.resourceRepository = resourceRepository;
        this.tenantRepository = tenantRepository;
        this.holdService = holdService;
        this.holdRepository = holdRepository;
        this.bookingRepository = bookingRepository;
        this.promotions = meterRegistry.counter("slotqueue_waitlist_promotions_total");
    }

    @Transactional
    public void promoteForSlot(UUID tenantId, UUID slotId) {
        if (holdRepository.findActiveBySlot(slotId).isPresent()) return;
        List<WaitlistEntry> waiting = waitlistRepository.findByTenantIdAndStatus(tenantId, WaitlistEntry.Status.waiting)
            .stream().filter(w -> slotId.equals(w.getSlotId())).collect(Collectors.toList());
        if (waiting.isEmpty()) return;

        TimeSlot slot = slotRepository.findById(slotId).orElse(null);
        if (slot == null) return;
        Resource resource = resourceRepository.findById(slot.getResourceId()).orElse(null);
        UUID locationId = resource == null ? null : resource.getLocationId();
        List<PriorityRule> rules = locationId == null ? List.of()
            : ruleRepository.findActiveByLocation(locationId);

        Tenant tenant = tenantRepository.findById(tenantId).orElse(null);
        int ttl = tenant == null ? 5 : tenant.ttlMinutes();

        WaitlistEntry best = waiting.stream()
            .sorted(Comparator.comparingInt((WaitlistEntry w) -> computeScore(w, rules, tenant)).reversed()
                .thenComparing(WaitlistEntry::getCreatedAt))
            .findFirst().orElseThrow();

        holdService.createPromotedHold(tenantId, slotId, best.getEmail(), ttl, best.getMemberTier());

        best.setStatus(WaitlistEntry.Status.promoted);
        best.setPromotedAt(Instant.now());
        waitlistRepository.save(best);
        promotions.increment();
    }

    private int computeScore(WaitlistEntry entry, List<PriorityRule> rules, Tenant tenant) {
        int score = 0;
        for (PriorityRule r : rules) {
            if ("member_tier".equals(r.getType().name()) && entry.getMemberTier() != null) {
                score += r.getWeight();
            }
            if ("fewer_bookings_this_week".equals(r.getType().name())) {
                long bookingsThisWeek = countConfirmedThisWeek(entry.getEmail(), tenant);
                score += r.getWeight() * Math.max(0, 1000 - (int) bookingsThisWeek);
            }
        }
        return score;
    }

    private long countConfirmedThisWeek(String email, Tenant tenant) {
        ZonedDateTime now = ZonedDateTime.now(tenant.zoneId());
        ZonedDateTime start = now.toLocalDate()
            .with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
            .atStartOfDay(tenant.zoneId());
        return bookingRepository.findByTenantId(tenant.getId()).stream()
            .filter(booking -> booking.getStatus() == Booking.Status.confirmed)
            .filter(booking -> email.equalsIgnoreCase(booking.getEmail()))
            .filter(booking -> booking.getConfirmedAt() != null
                && booking.getConfirmedAt().isAfter(start.toInstant()))
            .count();
    }
}
