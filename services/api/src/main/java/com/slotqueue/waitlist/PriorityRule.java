package com.slotqueue.waitlist;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "priority_rules")
public class PriorityRule {

    public enum Type { member_tier, fewer_bookings_this_week }

    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "location_id", nullable = false)
    private UUID locationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Type type;

    @Column(nullable = false)
    private Integer weight = 1;

    @Column(nullable = false)
    private Integer position = 0;

    @Column(nullable = false)
    private Boolean active = true;

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getLocationId() { return locationId; }
    public void setLocationId(UUID locationId) { this.locationId = locationId; }
    public Type getType() { return type; }
    public void setType(Type type) { this.type = type; }
    public Integer getWeight() { return weight; }
    public void setWeight(Integer weight) { this.weight = weight; }
    public Integer getPosition() { return position; }
    public void setPosition(Integer position) { this.position = position; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}
