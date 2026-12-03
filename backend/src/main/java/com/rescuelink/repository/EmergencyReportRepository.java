package com.rescuelink.repository;

import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.entity.ReportStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the EmergencyReport entity.
 * Supports status filtering and chronological sorting for hospital dispatchers.
 */
@Repository
public interface EmergencyReportRepository extends JpaRepository<EmergencyReport, Long> {

    /**
     * Find reports by lifecycle status, ordered newest first.
     * Used by GET /api/reports?status=PENDING
     */
    List<EmergencyReport> findByStatusOrderByReportedAtDesc(ReportStatus status);

    /**
     * Retrieve all emergency reports ordered newest first.
     */
    List<EmergencyReport> findAllByOrderByReportedAtDesc();

    /**
     * Count reports currently in a given status (e.g. pending dispatch queue depth).
     */
    long countByStatus(ReportStatus status);

    /**
     * Look up a report by its public tracking token (for anonymous reporters).
     */
    Optional<EmergencyReport> findByTrackingToken(String trackingToken);
}
