package com.slotqueue.waitlist;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.UUID;

@Repository
public interface PriorityRuleRepository extends JpaRepository<PriorityRule, UUID> {
    @Query("SELECT r FROM PriorityRule r WHERE r.locationId = :locationId AND r.active = true " +
           "ORDER BY r.position ASC")
    List<PriorityRule> findActiveByLocation(@Param("locationId") UUID locationId);
}
