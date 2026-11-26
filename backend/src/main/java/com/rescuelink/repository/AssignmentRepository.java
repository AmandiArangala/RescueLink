package com.rescuelink.repository;

import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.Assignment.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    Optional<Assignment> findFirstByAmbulanceIdAndStatusOrderByAssignedAtDesc(
            String ambulanceId, AssignmentStatus status);

    /** Assignments in {@code status} whose response deadline is before {@code cutoff}. */
    List<Assignment> findByStatusAndResponseDeadlineBefore(AssignmentStatus status, Instant cutoff);
}
