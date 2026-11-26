package com.rescuelink.repository;

import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.Assignment.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    Optional<Assignment> findFirstByAmbulanceIdAndStatusOrderByAssignedAtDesc(
            String ambulanceId, AssignmentStatus status);

    /** All assignments in {@code status}, e.g. those still awaiting a response. */
    List<Assignment> findByStatus(AssignmentStatus status);

    /** Returns true if the given report has an assignment in {@code status}. */
    boolean existsByReportIdAndStatus(Long reportId, AssignmentStatus status);
}
