package com.rescuelink.repository;

import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.Assignment.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    Optional<Assignment> findFirstByAmbulanceIdAndStatusOrderByAssignedAtDesc(
            String ambulanceId, AssignmentStatus status);

    /** All assignments in {@code status}, e.g. those still awaiting a response. */
    List<Assignment> findByStatus(AssignmentStatus status);

    /**
     * Every assignment with its report and ambulance in ONE query, newest first.
     * findAll() issued an extra query per row for the eager associations, which
     * took ~6 s against the remote database and held a pool connection meanwhile.
     */
    @Query("SELECT a FROM Assignment a JOIN FETCH a.report JOIN FETCH a.ambulance "
            + "ORDER BY a.assignedAt DESC")
    List<Assignment> findAllWithDetails();

    /** Same as {@link #findAllWithDetails()}, limited to the given statuses. */
    @Query("SELECT a FROM Assignment a JOIN FETCH a.report JOIN FETCH a.ambulance "
            + "WHERE a.status IN :statuses ORDER BY a.assignedAt DESC")
    List<Assignment> findWithDetailsByStatusIn(@Param("statuses") Collection<AssignmentStatus> statuses);

    /** One report's assignment history, newest first, in a single query. */
    @Query("SELECT a FROM Assignment a JOIN FETCH a.report r JOIN FETCH a.ambulance "
            + "WHERE r.id = :reportId ORDER BY a.assignedAt DESC")
    List<Assignment> findWithDetailsByReportId(@Param("reportId") Long reportId);

    /** Returns true if the given report has an assignment in {@code status}. */
    boolean existsByReportIdAndStatus(Long reportId, AssignmentStatus status);
}
