package com.slotqueue.app;

import com.slotqueue.booking.Booking;
import com.slotqueue.booking.BookingRepository;
import com.slotqueue.booking.ReservationHold;
import com.slotqueue.booking.ReservationHoldRepository;
import com.slotqueue.catalog.Resource;
import com.slotqueue.catalog.ResourceRepository;
import com.slotqueue.tenant.JwtService;
import com.slotqueue.tenant.PanelUser;
import com.slotqueue.tenant.PanelUserRepository;
import com.slotqueue.tenant.Tenant;
import com.slotqueue.tenant.TenantRepository;
import com.slotqueue.waitlist.WaitlistEntry;
import com.slotqueue.waitlist.WaitlistEntryRepository;
import com.slotqueue.waitlist.WaitlistService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.UUID;
import java.util.Map.Entry;
import com.slotqueue.booking.HoldService;
import com.slotqueue.waitlist.PriorityRule;
import com.slotqueue.waitlist.PriorityRuleRepository;
import org.springframework.jdbc.core.JdbcTemplate;

@RestController
public class PanelController {

    private final TenantRepository tenantRepository;
    private final PanelUserRepository userRepository;
    private final ResourceRepository resourceRepository;
    private final BookingRepository bookingRepository;
    private final WaitlistEntryRepository waitlistRepository;
    private final WaitlistService waitlistService;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final HoldService holdService;
    private final PriorityRuleRepository priorityRuleRepository;
    private final JdbcTemplate jdbc;

    public PanelController(TenantRepository tenantRepository,
                           PanelUserRepository userRepository,
                           ResourceRepository resourceRepository,
                           BookingRepository bookingRepository,
                           WaitlistEntryRepository waitlistRepository,
                           WaitlistService waitlistService,
                           JwtService jwtService,
                           PasswordEncoder passwordEncoder,
                           HoldService holdService,
                           PriorityRuleRepository priorityRuleRepository,
                           JdbcTemplate jdbc) {
        this.tenantRepository = tenantRepository;
        this.userRepository = userRepository;
        this.resourceRepository = resourceRepository;
        this.bookingRepository = bookingRepository;
        this.waitlistRepository = waitlistRepository;
        this.waitlistService = waitlistService;
        this.jwtService = jwtService;
        this.passwordEncoder = passwordEncoder;
        this.holdService = holdService;
        this.priorityRuleRepository = priorityRuleRepository;
        this.jdbc = jdbc;
    }

    private static Map<String,Object> auth() {
        var a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !a.isAuthenticated()) return null;
        var d = (Map<String,Object>) a.getDetails();
        return d == null ? Collections.emptyMap() : d;
    }

    private static String role() {
        Map<String,Object> d = auth();
        return d == null ? null : (String) d.get("role");
    }

    private static UUID tenantId() {
        Map<String,Object> d = auth();
        return d == null ? null : UUID.fromString((String) d.get("tenantId"));
    }

    @PostMapping("/app/login")
    public ResponseEntity<Object> login(@RequestParam String slug,
                                        @RequestParam String email,
                                        @RequestParam String password,
                                        HttpServletRequest request,
                                        HttpServletResponse res) {
        Tenant tenant = tenantRepository.findBySlug(slug)
            .orElseThrow(() -> new IllegalArgumentException("unknown tenant"));
        PanelUser user = userRepository.findByTenantIdAndEmail(tenant.getId(), email)
            .orElseThrow(() -> new IllegalArgumentException("invalid credentials"));
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new IllegalArgumentException("invalid credentials");
        }
        String token = jwtService.createToken(tenant.getId(), user.getId(), user.getRole().name());
        Cookie c = new Cookie("SESSION", token);
        c.setHttpOnly(true);
        c.setPath("/");
        c.setMaxAge(60 * 60 * 8);
        c.setSecure(!request.getServerName().equals("localhost")
            && !request.getServerName().equals("127.0.0.1"));
        res.setHeader("Set-Cookie", "SESSION=" + token
            + "; Path=/; HttpOnly; Max-Age=28800; SameSite=Lax"
            + (c.getSecure() ? "; Secure" : ""));
        return ResponseEntity.ok(Map.of("code", "LOGGED_IN"));
    }

    @GetMapping("/app/resources")
    public ResponseEntity<List<Map<String,Object>>> listResources() {
        UUID tid = tenantId();
        List<Resource> list = resourceRepository.findByTenantId(tid);
        List<Map<String,Object>> out = new ArrayList<>();
        for (Resource r : list) {
            out.add(Map.of("id", r.getId(), "locationId", r.getLocationId(), "sport", r.getSport(),
                "slotMinutes", r.getSlotMinutes(), "active", r.getActive()));
        }
        return ResponseEntity.ok(out);
    }

    @PostMapping("/app/resources")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Object> createResource(@RequestBody Map<String,Object> body) {
        UUID tid = tenantId();
        Tenant tenant = tenantRepository.findById(tid).orElseThrow();
        // quota: max resources
        long count = resourceRepository.countByTenantId(tid);
        if (count >= tenant.getMaxResources()) {
            return ResponseEntity.status(402).body(Map.of("code", "QUOTA_EXCEEDED", "plan", tenant.getPlan(),
                "limit", tenant.getMaxResources(), "used", count));
        }
        Resource r = new Resource();
        r.setId(UUID.randomUUID());
        r.setTenantId(tid);
        r.setLocationId(UUID.fromString((String) body.get("locationId")));
        r.setSport(Resource.Sport.valueOf((String) body.get("sport")));
        r.setSlotMinutes(((Number) body.get("slotMinutes")).intValue());
        r.setActive(true);
        resourceRepository.save(r);
        return ResponseEntity.status(201).body(Map.of("id", r.getId()));
    }

    @GetMapping("/app/occupancy")
    public ResponseEntity<Map<String,Object>> occupancy(@RequestParam(required = false) String day) {
        UUID tid = tenantId();
        LocalDate d = (day == null) ? LocalDate.now() : LocalDate.parse(day);
        long slots = jdbc.queryForObject(
            "SELECT count(*) FROM time_slots WHERE tenant_id=? " +
            "AND starts_at >= ?::date AND starts_at < (?::date + interval '1 day')",
            Long.class, tid, d, d);
        long confirmed = 0;
        List<Booking> bookings = bookingRepository.findByTenantId(tid);
        for (Booking b : bookings) {
            if (b.getConfirmedAt() != null && b.getConfirmedAt().atZone(ZoneId.systemDefault()).toLocalDate().equals(d)) confirmed++;
        }
        return ResponseEntity.ok(Map.of("day", d, "confirmed", confirmed, "slots", slots));
    }

    @GetMapping("/app/bookings")
    public ResponseEntity<List<Map<String,Object>>> listBookings() {
        UUID tid = tenantId();
        List<Booking> list = bookingRepository.findByTenantId(tid);
        List<Map<String,Object>> out = new ArrayList<>();
        for (Booking b : list) {
            out.add(Map.of("id", b.getId(), "slotId", b.getSlotId(), "status", b.getStatus(),
                "email", b.getEmail(), "confirmedAt", b.getConfirmedAt()));
        }
        return ResponseEntity.ok(out);
    }

    @GetMapping("/app/waitlist")
    public ResponseEntity<List<Map<String,Object>>> listWaitlist() {
        UUID tid = tenantId();
        List<WaitlistEntry> list = waitlistRepository.findByTenantIdAndStatus(tid, WaitlistEntry.Status.waiting);
        List<Map<String,Object>> out = new ArrayList<>();
        for (WaitlistEntry w : list) {
            out.add(Map.of("id", w.getId(), "slotId", w.getSlotId(), "email", w.getEmail(),
                "score", w.getPriorityScore(), "status", w.getStatus()));
        }
        return ResponseEntity.ok(out);
    }

    @PostMapping("/app/waitlist/{id}/promote")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ResponseEntity<Object> promoteManual(@PathVariable UUID id) {
        UUID tid = tenantId();
        WaitlistEntry entry = waitlistRepository.findByIdAndTenant(id, tid)
            .orElseThrow(() -> new IllegalArgumentException("entry not found"));
        waitlistService.promoteForSlot(tid, entry.getSlotId());
        return ResponseEntity.ok(Map.of("code", "PROMOTED"));
    }

    @PostMapping("/app/bookings/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATOR')")
    public ResponseEntity<Object> cancelBooking(@PathVariable UUID id) {
        UUID tid = tenantId();
        Tenant tenant = tenantRepository.findById(tid).orElseThrow();
        HoldService.HoldOutcome outcome = holdService.cancelBooking(tenant.getSlug(), id);
        return ResponseEntity.status(outcome.code()).body(outcome.body());
    }

    @GetMapping("/app/rules")
    public ResponseEntity<List<Map<String,Object>>> listRules(@RequestParam UUID locationId) {
        List<PriorityRule> rules = priorityRuleRepository.findActiveByLocation(locationId);
        List<Map<String,Object>> out = new ArrayList<>();
        for (PriorityRule rule : rules) {
            out.add(Map.of("id", rule.getId(), "locationId", rule.getLocationId(),
                "type", rule.getType(), "weight", rule.getWeight(),
                "position", rule.getPosition(), "active", rule.getActive()));
        }
        return ResponseEntity.ok(out);
    }

    @PostMapping("/app/rules")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Object> createRule(@RequestBody Map<String,Object> body) {
        UUID tid = tenantId();
        Tenant tenant = tenantRepository.findById(tid).orElseThrow();
        long activeCount = priorityRuleRepository
            .findActiveByLocation(UUID.fromString((String) body.get("locationId"))).size();
        if (tenant.getPlan() == Tenant.Plan.STARTER && activeCount >= 1) {
            return ResponseEntity.status(402).body(Map.of("code","QUOTA_EXCEEDED",
                "plan","STARTER","limit",1,"used",activeCount));
        }
        if (tenant.getPlan() != Tenant.Plan.ENTERPRISE && activeCount >= 5) {
            return ResponseEntity.status(402).body(Map.of("code","QUOTA_EXCEEDED",
                "plan",tenant.getPlan(),"limit",5,"used",activeCount));
        }
        PriorityRule rule = new PriorityRule();
        rule.setLocationId(UUID.fromString((String) body.get("locationId")));
        rule.setType(PriorityRule.Type.valueOf((String) body.get("type")));
        rule.setWeight(((Number) body.getOrDefault("weight", 1)).intValue());
        rule.setPosition(((Number) body.getOrDefault("position", 0)).intValue());
        rule.setActive(Boolean.TRUE.equals(body.get("active")));
        priorityRuleRepository.save(rule);
        return ResponseEntity.status(201).body(Map.of("id", rule.getId()));
    }

    @GetMapping("/app/settings")
    public ResponseEntity<Map<String,Object>> settings() {
        UUID tid = tenantId();
        Tenant tenant = tenantRepository.findById(tid).orElseThrow();
        int price = switch (tenant.getPlan()) {
            case STARTER -> 49;
            case PRO -> 149;
            case ENTERPRISE -> 499;
        };
        return ResponseEntity.ok(Map.of("plan", tenant.getPlan(), "ttlMinutes", tenant.ttlMinutes(),
            "maxResources", tenant.getMaxResources(), "maxBookingsPerMonth", tenant.getMaxBookingsPerMonth(),
            "monthlyPriceUsd", price));
    }
}
