package com.slotqueue.booking;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ReservationHoldRepository extends JpaRepository<ReservationHold, UUID> {

    Optional<ReservationHold> findByHoldToken(UUID holdToken);

    @Query("SELECT h FROM ReservationHold h WHERE h.slotId = :slotId AND h.status = 'active'")
    Optional<ReservationHold> findActiveBySlot(@Param("slotId") UUID slotId);

    @Query("SELECT h FROM ReservationHold h WHERE h.email = :email AND h.tenantId = :tenantId AND h.status = 'active'")
    Optional<ReservationHold> findActiveByEmail(@Param("email") String email, @Param("tenantId") UUID tenantId);

    @Query("UPDATE ReservationHold h SET h.status = 'expired' WHERE h.status = 'active' AND h.expiresAt < :now")
    int expireOlderThan(@Param("now") Instant now);

    List<ReservationHold> findByEmailAndTenantIdAndStatus(String email, UUID tenantId, ReservationHold.Status status);
}
