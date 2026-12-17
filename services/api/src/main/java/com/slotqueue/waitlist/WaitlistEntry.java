package com.slotqueue.waitlist;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "waitlist_entries")
public class WaitlistEntry {

    public enum Status { waiting, promoted, expired, cancelled }

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false)
    private UUID tenantId;

    @Column(name = "slot_id")
    private UUID slotId;

    @Column(name = "resource_id")
    private UUID resourceId;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(nullable = false)
    private String email;

    @Column(name = "priority_score", nullable = false)
    private Integer priorityScore = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.waiting;

    @Column(name = "member_tier")
    private String memberTier;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "promoted_at")
    private Instant promotedAt;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public UUID getSlotId() { return slotId; }
    public void setSlotId(UUID slotId) { this.slotId = slotId; }
    public UUID getResourceId() { return resourceId; }
    public void setResourceId(UUID resourceId) { this.resourceId = resourceId; }
    public Instant getStartsAt() { return startsAt; }
    public void setStartsAt(Instant startsAt) { this.startsAt = startsAt; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public Integer getPriorityScore() { return priorityScore; }
    public void setPriorityScore(Integer priorityScore) { this.priorityScore = priorityScore; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public String getMemberTier() { return memberTier; }
    public void setMemberTier(String memberTier) { this.memberTier = memberTier; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getPromotedAt() { return promotedAt; }
    public void setPromotedAt(Instant promotedAt) { this.promotedAt = promotedAt; }
}
