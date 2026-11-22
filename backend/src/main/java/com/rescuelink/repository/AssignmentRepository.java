package com.rescuelink.repository;

import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.Assignment.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    Optional<Assignment> findFirstByAmbulanceIdAndStatusOrderByAssignedAtDesc(
            String ambulanceId, AssignmentStatus status);
}
