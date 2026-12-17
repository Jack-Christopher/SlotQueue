package com.slotqueue.tenant;

import com.slotqueue.catalog.Location;
import com.slotqueue.catalog.LocationRepository;
import com.slotqueue.catalog.Resource;
import com.slotqueue.catalog.ResourceRepository;
import com.slotqueue.catalog.SlotMaterializer;
import com.slotqueue.billing.MonthlyCounter;
import com.slotqueue.billing.MonthlyCounterId;
import com.slotqueue.billing.MonthlyCounterRepository;
import com.slotqueue.waitlist.PriorityRule;
import com.slotqueue.waitlist.PriorityRuleRepository;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.springframework.security.crypto.password.PasswordEncoder;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "slotqueue.seed-demo", havingValue = "true")
public class DemoSeed implements ApplicationRunner {

    private final TenantRepository tenantRepository;
    private final LocationRepository locationRepository;
    private final ResourceRepository resourceRepository;
    private final SlotMaterializer slotMaterializer;
    private final PanelUserRepository panelUserRepository;
    private final PriorityRuleRepository priorityRuleRepository;
    private final MonthlyCounterRepository monthlyCounterRepository;
    private final JdbcTemplate jdbc;
    private final String demoPassword;
    private final PasswordEncoder passwordEncoder;

    public DemoSeed(TenantRepository tenantRepository,
                    LocationRepository locationRepository,
                    ResourceRepository resourceRepository,
                    SlotMaterializer slotMaterializer,
                    PanelUserRepository panelUserRepository,
                    PriorityRuleRepository priorityRuleRepository,
                    MonthlyCounterRepository monthlyCounterRepository,
                    JdbcTemplate jdbc,
                    @Value("${SEED_DEMO_PASSWORD:}") String demoPassword,
                    PasswordEncoder passwordEncoder) {
        this.tenantRepository = tenantRepository;
        this.locationRepository = locationRepository;
        this.resourceRepository = resourceRepository;
        this.slotMaterializer = slotMaterializer;
        this.panelUserRepository = panelUserRepository;
        this.priorityRuleRepository = priorityRuleRepository;
        this.monthlyCounterRepository = monthlyCounterRepository;
        this.jdbc = jdbc;
        this.demoPassword = demoPassword;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(org.springframework.boot.ApplicationArguments args) {
        seedClubNorte();
        seedClubCuota();
    }

    private void seedClubNorte() {
        if (tenantRepository.findBySlug("club-norte").isPresent()) return;

        Tenant tenant = new Tenant();
        tenant.setSlug("club-norte");
        tenant.setPlan(Tenant.Plan.PRO);
        tenant.setTimezone("America/Bogota");
        tenant.setTtlHoldMinutes(3);
        tenant.setMaxLocations(3);
        tenant.setMaxResources(30);
        tenant.setMaxBookingsPerMonth(5000);
        tenant.setMaxPanelUsers(2);
        tenant = tenantRepository.saveAndFlush(tenant);
        applyTenantGUC(tenant.getId());

        Location location = new Location();
        location.setId(UUID.randomUUID());
        location.setTenantId(tenant.getId());
        location.setName("Sede Norte");
        location = locationRepository.saveAndFlush(location);

        seedResource(tenant, location, Resource.Sport.tennis, 60);
        seedResource(tenant, location, Resource.Sport.padel, 90);
        seedResource(tenant, location, Resource.Sport.pool, 45);
        seedResource(tenant, location, Resource.Sport.pool, 45);
        seedResource(tenant, location, Resource.Sport.basketball, 60);

        PriorityRule rule = new PriorityRule();
        rule.setLocationId(location.getId());
        rule.setType(PriorityRule.Type.member_tier);
        rule.setWeight(10);
        rule.setPosition(1);
        rule.setActive(true);
        priorityRuleRepository.save(rule);

        if (!demoPassword.isBlank()) {
            PanelUser admin = new PanelUser();
            admin.setTenantId(tenant.getId());
            admin.setEmail("admin@club-norte.demo");
            admin.setPasswordHash(passwordEncoder.encode(demoPassword));
            admin.setRole(PanelUser.Role.ADMIN);
            panelUserRepository.save(admin);
        }
    }

    private void seedClubCuota() {
        Tenant tenant = tenantRepository.findBySlug("club-cuota").orElseGet(() -> {
            Tenant newTenant = new Tenant();
            newTenant.setSlug("club-cuota");
            newTenant.setPlan(Tenant.Plan.STARTER);
            newTenant.setTimezone("America/Bogota");
            newTenant.setTtlHoldMinutes(3);
            newTenant.setMaxLocations(1);
            newTenant.setMaxResources(5);
            newTenant.setMaxBookingsPerMonth(500);
            newTenant.setMaxPanelUsers(2);
            return tenantRepository.saveAndFlush(newTenant);
        });
        applyTenantGUC(tenant.getId());

        Location location = locationRepository.findAll().stream()
            .filter(item -> tenant.getId().equals(item.getTenantId()))
            .findFirst()
            .orElseGet(() -> {
                Location newLocation = new Location();
                newLocation.setId(UUID.randomUUID());
                newLocation.setTenantId(tenant.getId());
                newLocation.setName("Sede Cuota");
                return locationRepository.saveAndFlush(newLocation);
            });

        if (resourceRepository.findByTenantId(tenant.getId()).isEmpty()) {
            seedResource(tenant, location, Resource.Sport.tennis, 60);
        }

        String yearMonth = DateTimeFormatter.ofPattern("yyyy-MM")
            .withZone(tenant.zoneId())
            .format(java.time.Instant.now());
        MonthlyCounter counter = monthlyCounterRepository
            .findByTenantIdAndYearMonth(tenant.getId(), yearMonth)
            .orElseGet(() -> {
                MonthlyCounter newCounter = new MonthlyCounter();
                newCounter.setId(new MonthlyCounterId(tenant.getId(), yearMonth));
                return newCounter;
            });
        counter.setConfirmedBookings(500);
        monthlyCounterRepository.save(counter);
    }

    private void seedResource(Tenant tenant, Location location, Resource.Sport sport, int minutes) {
        Resource resource = new Resource();
        resource.setId(UUID.randomUUID());
        resource.setTenantId(tenant.getId());
        resource.setLocationId(location.getId());
        resource.setSport(sport);
        resource.setSlotMinutes(minutes);
        resource.setActive(true);
        resource.setWeeklySchedule("{\"monday\":{\"open\":\"08:00\",\"close\":\"20:00\"},"
            + "\"tuesday\":{\"open\":\"08:00\",\"close\":\"20:00\"},"
            + "\"wednesday\":{\"open\":\"08:00\",\"close\":\"20:00\"},"
            + "\"thursday\":{\"open\":\"08:00\",\"close\":\"20:00\"},"
            + "\"friday\":{\"open\":\"08:00\",\"close\":\"20:00\"},"
            + "\"saturday\":{\"open\":\"09:00\",\"close\":\"17:00\"},"
            + "\"sunday\":{\"open\":\"09:00\",\"close\":\"13:00\"}}");
        resource = resourceRepository.saveAndFlush(resource);

        LocalDateTime now = LocalDateTime.now();
        slotMaterializer.materialize(resource, now, now.plusDays(14), tenant.zoneId());
    }

    private void applyTenantGUC(UUID tenantId) {
        jdbc.queryForObject("SELECT set_config('app.tenant_id', ?::text, true)",
            String.class, tenantId.toString());
    }
}
