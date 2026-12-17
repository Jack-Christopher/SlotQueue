package com.slotqueue.booking;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reservation_holds")
public class ReservationHold {

    public enum Status { active, confirmed, expired, released }

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false)
    private UUID tenantId;

    @Column(nullable = false)
    private UUID slotId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.active;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "hold_token", nullable = false, unique = true)
    private UUID holdToken;

    @Column(nullable = false)
    private String email;

    @Column(name = "idempotency_key", nullable = false)
    private String idempotencyKey;

    @Column(name = "member_tier")
    private String memberTier;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getTenantId() { return tenantId; }
    public void setTenantId(UUID tenantId) { this.tenantId = tenantId; }
    public UUID getSlotId() { return slotId; }
    public void setSlotId(UUID slotId) { this.slotId = slotId; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public UUID getHoldToken() { return holdToken; }
    public void setHoldToken(UUID holdToken) { this.holdToken = holdToken; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public String getMemberTier() { return memberTier; }
    public void setMemberTier(String memberTier) { this.memberTier = memberTier; }
}
