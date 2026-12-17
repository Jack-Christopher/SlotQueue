package com.slotqueue.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

@Repository
public interface ResourceRepository extends JpaRepository<Resource, UUID> {
    List<Resource> findByTenantId(UUID tenantId);

    @Query("SELECT count(r) FROM Resource r WHERE r.tenantId = :tenantId")
    Long countByTenantId(@Param("tenantId") UUID tenantId);
}
