package com.rescuelink.repository;

import com.rescuelink.entity.Ambulance;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AmbulanceRepository extends JpaRepository<Ambulance, String> {}
