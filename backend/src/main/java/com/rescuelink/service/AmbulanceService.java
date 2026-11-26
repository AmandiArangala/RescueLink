package com.rescuelink.service;

import com.rescuelink.dto.AmbulanceDtos.AmbulanceResponse;
import com.rescuelink.dto.AmbulanceDtos.StatusHistoryResponse;

import java.util.List;

/**
 * Member 4 - fleet monitoring and availability management operations
 * (docs/api-contract.md Section 5).
 */
public interface AmbulanceService {

    List<AmbulanceResponse> listAmbulances();

    AmbulanceResponse getAmbulance(String id);

    List<StatusHistoryResponse> getHistory(String id, int limit);

    AmbulanceResponse markOutOfService(String id);

    AmbulanceResponse returnToService(String id);
}

