package com.slotqueue.billing;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "monthly_counters")
public class MonthlyCounter {

    @EmbeddedId
    private MonthlyCounterId id;

    @Column(name = "confirmed_bookings", nullable = false)
    private Integer confirmedBookings = 0;

    public MonthlyCounterId getId() { return id; }
    public void setId(MonthlyCounterId id) { this.id = id; }
    public UUID getTenantId() { return id == null ? null : id.getTenantId(); }
    public String getYearMonth() { return id == null ? null : id.getYearMonth(); }
    public void setYearMonth(String yearMonth) {
        if (id == null) id = new MonthlyCounterId();
        id.setYearMonth(yearMonth);
        if (id.getTenantId() == null) throw new IllegalStateException("tenantId required");
    }
    public Integer getConfirmedBookings() { return confirmedBookings; }
    public void setConfirmedBookings(Integer confirmedBookings) { this.confirmedBookings = confirmedBookings; }
}
