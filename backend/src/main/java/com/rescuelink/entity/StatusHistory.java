package com.rescuelink.entity;

import com.rescuelink.entity.Ambulance.AmbulanceStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Member 4 - JPA entity representing the {@code status_history} table in Neon PostgreSQL.
 * Matches docs/api-contract.md (Section 10).
 */
@Entity
@Table(name = "status_history")
public class StatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ambulance_id", nullable = false)
    private Ambulance ambulance;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignment_id")
    private Assignment assignment;

    @Enumerated(EnumType.STRING)
    @Column(name = "old_status", nullable = false, length = 32)
    private AmbulanceStatus oldStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, length = 32)
    private AmbulanceStatus newStatus;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    public StatusHistory() {
    }

    public StatusHistory(
            Ambulance ambulance,
            Assignment assignment,
            AmbulanceStatus oldStatus,
            AmbulanceStatus newStatus,
            Instant changedAt
    ) {
        this.ambulance = ambulance;
        this.assignment = assignment;
        this.oldStatus = oldStatus;
        this.newStatus = newStatus;
        this.changedAt = changedAt != null ? changedAt : Instant.now();
    }

    @PrePersist
    protected void onCreate() {
        if (this.changedAt == null) {
            this.changedAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Ambulance getAmbulance() {
        return ambulance;
    }

    public void setAmbulance(Ambulance ambulance) {
        this.ambulance = ambulance;
    }

    public Assignment getAssignment() {
        return assignment;
    }

    public void setAssignment(Assignment assignment) {
        this.assignment = assignment;
    }

    public AmbulanceStatus getOldStatus() {
        return oldStatus;
    }

    public void setOldStatus(AmbulanceStatus oldStatus) {
        this.oldStatus = oldStatus;
    }

    public AmbulanceStatus getNewStatus() {
        return newStatus;
    }

    public void setNewStatus(AmbulanceStatus newStatus) {
        this.newStatus = newStatus;
    }

    public Instant getChangedAt() {
        return changedAt;
    }

    public void setChangedAt(Instant changedAt) {
        this.changedAt = changedAt;
    }
}

