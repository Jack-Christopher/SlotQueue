package com.slotqueue.booking;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ProcessedCommandRepository extends JpaRepository<ProcessedCommand, ProcessedCommandId> {
    Optional<ProcessedCommand> findById_TenantIdAndId_IdempotencyKey(UUID tenantId, String idempotencyKey);
}
