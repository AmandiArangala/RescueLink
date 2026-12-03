package com.rescuelink.service;

import com.rescuelink.dto.AmbulanceDtos.AmbulanceResponse;
import com.rescuelink.dto.AmbulanceDtos.StatusHistoryResponse;
import com.rescuelink.entity.Ambulance;
import com.rescuelink.entity.Ambulance.AmbulanceStatus;
import com.rescuelink.exception.ResourceNotFoundException;
import com.rescuelink.repository.AmbulanceRepository;
import com.rescuelink.repository.StatusHistoryRepository;
import com.rescuelink.service.AmbulanceExceptions.InvalidStateException;
import com.rescuelink.service.AmbulanceExceptions.ValidationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Comparator;
import java.util.List;

/**
 * Member 4 - implementation of fleet availability management and status history queries.
 * Note: {@code reachable} is never modified here; only the UDP heartbeat monitor changes it.
 */
@Service
public class AmbulanceServiceImpl implements AmbulanceService {

    private static final int MAX_HISTORY_LIMIT = 200;

    private final AmbulanceRepository ambulanceRepository;
    private final StatusHistoryRepository statusHistoryRepository;
    private final StatusHistoryService statusHistoryService;
    private final AmbulanceEventPublisher eventPublisher;

    public AmbulanceServiceImpl(
            AmbulanceRepository ambulanceRepository,
            StatusHistoryRepository statusHistoryRepository,
            StatusHistoryService statusHistoryService,
            AmbulanceEventPublisher eventPublisher
    ) {
        this.ambulanceRepository = ambulanceRepository;
        this.statusHistoryRepository = statusHistoryRepository;
        this.statusHistoryService = statusHistoryService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AmbulanceResponse> listAmbulances() {
        return ambulanceRepository.findAll().stream()
                .sorted(Comparator.comparing(Ambulance::getId))
                .map(AmbulanceResponse::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AmbulanceResponse getAmbulance(String id) {
        Ambulance ambulance = ambulanceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ambulance " + id + " not found"));
        return AmbulanceResponse.from(ambulance);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StatusHistoryResponse> getHistory(String id, int limit) {
        if (limit < 1 || limit > MAX_HISTORY_LIMIT) {
            throw new ValidationException("limit must be between 1 and " + MAX_HISTORY_LIMIT);
        }
        if (!ambulanceRepository.existsById(id)) {
            throw new ResourceNotFoundException("Ambulance " + id + " not found");
        }
        return statusHistoryRepository
                .findByAmbulanceIdOrderByChangedAtDescIdDesc(id, PageRequest.of(0, limit))
                .stream()
                .map(StatusHistoryResponse::from)
                .toList();
    }

    @Override
    @Transactional
    public AmbulanceResponse markOutOfService(String id) {
        return transitionStatus(id, AmbulanceStatus.AT_HOSPITAL, AmbulanceStatus.OUT_OF_SERVICE);
    }

    @Override
    @Transactional
    public AmbulanceResponse returnToService(String id) {
        return transitionStatus(id, AmbulanceStatus.OUT_OF_SERVICE, AmbulanceStatus.AT_HOSPITAL);
    }

    private AmbulanceResponse transitionStatus(
            String id,
            AmbulanceStatus expectedFrom,
            AmbulanceStatus targetTo
    ) {
        Ambulance ambulance = ambulanceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ambulance " + id + " not found"));

        if (ambulance.getStatus() != expectedFrom) {
            throw new InvalidStateException(
                    "Ambulance " + id + " must be " + expectedFrom + " to transition to " + targetTo
                            + " (current status: " + ambulance.getStatus() + ")");
        }

        ambulance.setStatus(targetTo);
        Ambulance saved = ambulanceRepository.save(ambulance);
        statusHistoryService.recordTransition(saved, expectedFrom, targetTo);
        publishUpdatedAfterCommit(saved);

        return AmbulanceResponse.from(saved);
    }

    private void publishUpdatedAfterCommit(Ambulance ambulance) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    eventPublisher.publishAmbulanceUpdated(ambulance);
                }
            });
        } else {
            eventPublisher.publishAmbulanceUpdated(ambulance);
        }
    }
}

