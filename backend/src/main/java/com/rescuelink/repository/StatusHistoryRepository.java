package com.rescuelink.repository;

import com.rescuelink.entity.StatusHistory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Member 4 - repository for ambulance status transitions ({@code status_history}).
 */
public interface StatusHistoryRepository extends JpaRepository<StatusHistory, Long> {

    List<StatusHistory> findByAmbulanceIdOrderByChangedAtDescIdDesc(String ambulanceId, Pageable pageable);
}

