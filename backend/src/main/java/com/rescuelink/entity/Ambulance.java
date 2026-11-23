package com.rescuelink.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "ambulances")
public class Ambulance {
    @Id
    private String id;
    private String vehicleNumber;
    private String displayName;
    @Enumerated(EnumType.STRING)
    private AmbulanceStatus status = AmbulanceStatus.AT_HOSPITAL;
    private boolean reachable;
    private Instant lastHeartbeatAt;
    private Instant updatedAt = Instant.now();

    public Ambulance() {}

    public Ambulance(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getVehicleNumber() { return vehicleNumber; }
    public void setVehicleNumber(String vehicleNumber) { this.vehicleNumber = vehicleNumber; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public AmbulanceStatus getStatus() { return status; }
    public void setStatus(AmbulanceStatus status) { this.status = status; this.updatedAt = Instant.now(); }
    public boolean isReachable() { return reachable; }
    public void setReachable(boolean reachable) { this.reachable = reachable; }
    public Instant getLastHeartbeatAt() { return lastHeartbeatAt; }
    public void setLastHeartbeatAt(Instant lastHeartbeatAt) { this.lastHeartbeatAt = lastHeartbeatAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public enum AmbulanceStatus {
        AT_HOSPITAL, ASSIGNED, ON_EMERGENCY, RETURNING, OUT_OF_SERVICE
    }
}
