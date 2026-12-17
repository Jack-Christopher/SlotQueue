package com.slotqueue.waitlist;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WaitlistEntryRepository extends JpaRepository<WaitlistEntry, UUID> {

    @Query("SELECT w FROM WaitlistEntry w WHERE w.slotId = :slotId AND w.status = 'waiting' " +
           "ORDER BY w.priorityScore DESC, w.createdAt ASC")
    List<WaitlistEntry> findWaitingBySlotOrderByScore(@Param("slotId") UUID slotId);

    @Query("SELECT w FROM WaitlistEntry w WHERE w.id = :id AND w.tenantId = :tenantId")
    Optional<WaitlistEntry> findByIdAndTenant(@Param("id") UUID id, @Param("tenantId") UUID tenantId);

    List<WaitlistEntry> findByTenantIdAndStatus(UUID tenantId, WaitlistEntry.Status status);
}
