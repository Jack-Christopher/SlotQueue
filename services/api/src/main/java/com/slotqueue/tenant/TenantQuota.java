package com.slotqueue.tenant;

import com.slotqueue.booking.QuotaExceededException;
import org.springframework.stereotype.Component;

@Component
public class TenantQuota {

    public void checkBooking(Tenant tenant, long confirmedThisMonth) {
        if (tenant.getPlan() == Tenant.Plan.STARTER && confirmedThisMonth >= tenant.getMaxBookingsPerMonth()) {
            throw new QuotaExceededException(
                "QUOTA_EXCEEDED",
                tenant.getPlan().name(),
                tenant.getMaxBookingsPerMonth(),
                (int) confirmedThisMonth
            );
        }
        if (tenant.getPlan() == Tenant.Plan.PRO && confirmedThisMonth >= tenant.getMaxBookingsPerMonth()) {
            throw new QuotaExceededException(
                "QUOTA_EXCEEDED",
                tenant.getPlan().name(),
                tenant.getMaxBookingsPerMonth(),
                (int) confirmedThisMonth
            );
        }
    }
}
