package com.slotqueue.booking;

import com.slotqueue.tenant.Tenant;
import com.slotqueue.tenant.TenantRepository;
import com.slotqueue.waitlist.WaitlistEntry;
import com.slotqueue.waitlist.WaitlistEntryRepository;
import com.slotqueue.catalog.TimeSlot;
import com.slotqueue.catalog.TimeSlotRepository;
import com.slotqueue.catalog.Resource;
import com.slotqueue.catalog.ResourceRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import java.util.UUID;
import jakarta.servlet.http.HttpServletRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.MDC;

@RestController
public class PublicController {

    private final HoldService holdService;
    private final TenantRepository tenantRepository;
    private final TimeSlotRepository timeSlotRepository;
    private final WaitlistEntryRepository waitlistRepository;
    private final ReservationHoldRepository holdRepository;
    private final BookingRepository bookingRepository;
    private final ResourceRepository resourceRepository;
    private final RedisCache redisCache;
    private final ObjectMapper objectMapper;

    public PublicController(HoldService holdService,
                            TenantRepository tenantRepository,
                            TimeSlotRepository timeSlotRepository,
                            WaitlistEntryRepository waitlistRepository,
                            ReservationHoldRepository holdRepository,
                            BookingRepository bookingRepository,
                            ResourceRepository resourceRepository,
                            RedisCache redisCache,
                            ObjectMapper objectMapper) {
        this.holdService = holdService;
        this.tenantRepository = tenantRepository;
        this.timeSlotRepository = timeSlotRepository;
        this.waitlistRepository = waitlistRepository;
        this.holdRepository = holdRepository;
        this.bookingRepository = bookingRepository;
        this.resourceRepository = resourceRepository;
        this.redisCache = redisCache;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/public/{slug}/holds")
    public ResponseEntity<Object> createHold(
            @PathVariable String slug,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody HoldRequest req,
            HttpServletRequest request,
            @RequestHeader(value = "traceparent", required = false) String traceparent) {
        Tenant tenant = tenantRepository.findBySlug(slug)
            .orElseThrow(() -> new IllegalArgumentException("unknown tenant"));
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank()) ip = request.getRemoteAddr();
        String rateKey = "rate:holds:" + tenant.getId() + ":" + ip;
        if (!redisCache.isRateAllowed(rateKey, 10)) {
            return ResponseEntity.status(429).body(Map.of("code", "RATE_LIMITED"));
        }
        MDC.put("tenant_id", tenant.getId().toString());
        MDC.put("slot_id", req.slotId().toString());
        HoldService.HoldOutcome o = holdService.hold(tenant.getSlug(), idempotencyKey, req);
        MDC.remove("tenant_id");
        MDC.remove("slot_id");
        ResponseEntity.BodyBuilder response = ResponseEntity.status(o.code());
        if (traceparent != null && !traceparent.isBlank()) {
            response.header("traceparent", traceparent);
        }
        return response.body(o.body());
    }

    @PostMapping("/public/{slug}/holds/{token}/confirm")
    public ResponseEntity<Object> confirm(
            @PathVariable String slug,
            @PathVariable UUID token,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        Tenant tenant = tenantRepository.findBySlug(slug)
            .orElseThrow(() -> new IllegalArgumentException("unknown tenant"));
        HoldService.HoldOutcome o = holdService.confirm(tenant.getSlug(), idempotencyKey, token);
        return ResponseEntity.status(o.code()).body(o.body());
    }

    @DeleteMapping("/public/{slug}/holds/{token}")
    public ResponseEntity<Object> release(
            @PathVariable String slug,
            @PathVariable UUID token) {
        Tenant tenant = tenantRepository.findBySlug(slug)
            .orElseThrow(() -> new IllegalArgumentException("unknown tenant"));
        HoldService.HoldOutcome o = holdService.release(tenant.getSlug(), token);
        return ResponseEntity.status(o.code()).body(o.body());
    }

    @PostMapping("/public/{slug}/waitlist")
    public ResponseEntity<Object> waitlist(
            @PathVariable String slug,
            @RequestParam UUID slotId,
            @RequestParam String email) {
        Tenant tenant = tenantRepository.findBySlug(slug)
            .orElseThrow(() -> new IllegalArgumentException("unknown tenant"));
        WaitlistEntry entry = new WaitlistEntry();
        entry.setTenantId(tenant.getId());
        entry.setSlotId(slotId);
        entry.setEmail(email);
        entry.setStatus(WaitlistEntry.Status.waiting);
        entry.setPriorityScore(0);
        entry.setMemberTier(null);
        waitlistRepository.save(entry);
        return ResponseEntity.status(201).body(Map.of("code", "WAITLISTED"));
    }

    @GetMapping("/public/{slug}/me/offers")
    public ResponseEntity<List<Map<String, Object>>> offers(
            @PathVariable String slug,
            @RequestParam String email) {
        Tenant tenant = tenantRepository.findBySlug(slug)
            .orElseThrow(() -> new IllegalArgumentException("unknown tenant"));
        List<ReservationHold> holds = holdRepository.findByEmailAndTenantIdAndStatus(
            email, tenant.getId(), ReservationHold.Status.active);
        List<Map<String, Object>> result = new ArrayList<>();
        for (ReservationHold h : holds) {
            result.add(Map.of("holdToken", h.getHoldToken(), "expiresAt", h.getExpiresAt(),
                "slotId", h.getSlotId(), "status", h.getStatus()));
        }
        return ResponseEntity.ok(result);
    }

    @GetMapping("/public/{slug}/availability")
    public ResponseEntity<List<Map<String,Object>>> availability(
            @PathVariable String slug,
            @RequestParam(required = false) UUID locationId,
            @RequestParam(required = false) String sport,
            @RequestParam(required = false) UUID resourceId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to) {
        Tenant tenant = tenantRepository.findBySlug(slug)
            .orElseThrow(() -> new IllegalArgumentException("unknown tenant"));
        String resourcePart = resourceId == null ? "all" : resourceId.toString();
        String dayPart = from == null || from.isBlank()
            ? java.time.LocalDate.now(tenant.zoneId()).toString()
            : from.substring(0, Math.min(10, from.length()));
        String cacheKey = "avail:" + tenant.getId() + ":" + resourcePart + ":" + dayPart;
        String cached = redisCache.getAvailability(cacheKey);
        if (cached != null && !cached.isBlank()) {
            try {
                List<Map<String,Object>> parsed = objectMapper.readValue(cached,
                    objectMapper.getTypeFactory().constructCollectionLikeType(List.class, Map.class));
                return ResponseEntity.ok(parsed);
            } catch (Exception ignored) {}
        }
        LocalDateTime start = from == null || from.isBlank()
            ? LocalDateTime.now(tenant.zoneId())
            : LocalDateTime.parse(from);
        LocalDateTime end = to == null || to.isBlank()
            ? start.plusDays(14)
            : LocalDateTime.parse(to);

        List<TimeSlot> slots = timeSlotRepository
            .findByTenantIdAndStartsAtAfterOrderByStartsAtAsc(tenant.getId(), start);
        List<Map<String,Object>> result = new ArrayList<>();
        for (TimeSlot slot : slots) {
            if (slot.getStartsAt().isAfter(end)) break;
            Optional<Resource> resource = resourceRepository.findById(slot.getResourceId());
            if (resource.isPresent()) {
                if (resourceId != null && !resourceId.equals(slot.getResourceId())) continue;
                if (locationId != null && !locationId.equals(resource.get().getLocationId())) continue;
                if (sport != null && !sport.isBlank()
                        && !sport.equalsIgnoreCase(resource.get().getSport().name())) continue;
            }

            boolean occupied = bookingRepository
                .findBySlotIdAndStatusNot(slot.getId(), Booking.Status.cancelled)
                .isPresent();
            if (!occupied) {
                Optional<ReservationHold> active = holdRepository.findActiveBySlot(slot.getId());
                occupied = active.isPresent() && active.get().getExpiresAt().isAfter(Instant.now());
            }
            result.add(Map.of(
                "id", slot.getId(),
                "resourceId", slot.getResourceId(),
                "startsAt", slot.getStartsAt().toString(),
                "endsAt", slot.getEndsAt().toString(),
                "occupied", occupied
            ));
        }
        try {
            redisCache.setAvailability(cacheKey, objectMapper.writeValueAsString(result));
        } catch (Exception ignored) {}
        return ResponseEntity.ok(result);
    }

    @GetMapping("/public/{slug}/slots")
    public ResponseEntity<List<Map<String,Object>>> slots(@PathVariable String slug) {
        Tenant tenant = tenantRepository.findBySlug(slug)
            .orElseThrow(() -> new IllegalArgumentException("unknown tenant"));
        List<TimeSlot> list = timeSlotRepository.findByTenantIdAndStartsAtAfterOrderByStartsAtAsc(
            tenant.getId(), LocalDateTime.now());
        List<Map<String,Object>> result = new ArrayList<>();
        for (TimeSlot s : list) {
            result.add(Map.of(
                "id", s.getId(),
                "startsAt", s.getStartsAt().toString(),
                "endsAt", s.getEndsAt().toString()
            ));
        }
        return ResponseEntity.ok(result);
    }
}
