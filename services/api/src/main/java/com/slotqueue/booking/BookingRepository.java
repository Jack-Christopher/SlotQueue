package com.slotqueue.booking;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BookingRepository extends JpaRepository<Booking, UUID> {
    Optional<Booking> findBySlotId(UUID slotId);

    Optional<Booking> findBySlotIdAndStatusNot(UUID slotId, Booking.Status status);

    List<Booking> findByTenantId(UUID tenantId);
}
