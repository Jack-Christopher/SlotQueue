package com.slotqueue.billing;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

@Embeddable
public class MonthlyCounterId implements Serializable {

    @Column(name = "tenant_id")
    private UUID tenantId;

    @Column(name = "year_month", length = 7)
    private String yearMonth;

    public MonthlyCounterId() {}

    public MonthlyCounterId(UUID tenantId, String yearMonth) {
        this.tenantId = tenantId;
        this.yearMonth = yearMonth;
    }

    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public String getYearMonth() { return yearMonth; }
    public void setYearMonth(String yearMonth) { this.yearMonth = yearMonth; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MonthlyCounterId that)) return false;
        return Objects.equals(tenantId, that.tenantId) && Objects.equals(yearMonth, that.yearMonth);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tenantId, yearMonth);
    }
}
