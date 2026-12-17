package com.slotqueue.tenant;

import jakarta.persistence.*;
import java.time.ZoneId;
import java.util.UUID;

@Entity
@Table(name = "tenants")
public class Tenant {

    public enum Plan { STARTER, PRO, ENTERPRISE }

    @Id
    @GeneratedValue
    private UUID id;

    @Column(unique = true, nullable = false)
    private String slug;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Plan plan = Plan.STARTER;

    @Column(nullable = false)
    private String timezone = "America/Bogota";

    @Column(name = "ttl_hold_minutes")
    private Integer ttlHoldMinutes;

    @Column(name = "max_locations")
    private Integer maxLocations = 1;

    @Column(name = "max_resources")
    private Integer maxResources = 5;

    @Column(name = "max_bookings_per_month")
    private Integer maxBookingsPerMonth = 500;

    @Column(name = "max_panel_users")
    private Integer maxPanelUsers = 2;

    @Column(name = "metrics_retention_days")
    private Integer metricsRetentionDays = 30;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public Plan getPlan() { return plan; }
    public void setPlan(Plan plan) { this.plan = plan; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public Integer getTtlHoldMinutes() { return ttlHoldMinutes; }
    public void setTtlHoldMinutes(Integer ttlHoldMinutes) { this.ttlHoldMinutes = ttlHoldMinutes; }
    public Integer getMaxLocations() { return maxLocations; }
    public void setMaxLocations(Integer maxLocations) { this.maxLocations = maxLocations; }
    public Integer getMaxResources() { return maxResources; }
    public void setMaxResources(Integer maxResources) { this.maxResources = maxResources; }
    public Integer getMaxBookingsPerMonth() { return maxBookingsPerMonth; }
    public void setMaxBookingsPerMonth(Integer maxBookingsPerMonth) { this.maxBookingsPerMonth = maxBookingsPerMonth; }
    public Integer getMaxPanelUsers() { return maxPanelUsers; }
    public void setMaxPanelUsers(Integer maxPanelUsers) { this.maxPanelUsers = maxPanelUsers; }
    public Integer getMetricsRetentionDays() { return metricsRetentionDays; }
    public void setMetricsRetentionDays(Integer metricsRetentionDays) { this.metricsRetentionDays = metricsRetentionDays; }

    public ZoneId zoneId() {
        return ZoneId.of(timezone);
    }

    public int ttlMinutes() {
        if (ttlHoldMinutes != null) return ttlHoldMinutes;
        return switch (plan) {
            case STARTER -> 3;
            case PRO, ENTERPRISE -> 5;
        };
    }

    public boolean quotaRejected() { return plan == Plan.STARTER; }
}
