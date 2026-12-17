package com.slotqueue.billing;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MonthlyCounterRepository extends JpaRepository<MonthlyCounter, MonthlyCounterId> {
    @Query("SELECT c FROM MonthlyCounter c WHERE c.id.tenantId = :tenantId AND c.id.yearMonth = :yearMonth")
    Optional<MonthlyCounter> findByTenantIdAndYearMonth(@Param("tenantId") UUID tenantId, @Param("yearMonth") String yearMonth);
}
