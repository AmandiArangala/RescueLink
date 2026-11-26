package com.rescuelink.service;

import com.rescuelink.dto.AmbulanceDtos.AmbulanceResponse;
import com.rescuelink.dto.AmbulanceDtos.StatusHistoryResponse;
import com.rescuelink.entity.Ambulance;
import com.rescuelink.entity.Ambulance.AmbulanceStatus;
import com.rescuelink.entity.StatusHistory;
import com.rescuelink.exception.ResourceNotFoundException;
import com.rescuelink.repository.AmbulanceRepository;
import com.rescuelink.repository.StatusHistoryRepository;
import com.rescuelink.service.AmbulanceExceptions.InvalidStateException;
import com.rescuelink.service.AmbulanceExceptions.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AmbulanceServiceTests {

    @Mock
    private AmbulanceRepository ambulanceRepository;

    @Mock
    private StatusHistoryRepository statusHistoryRepository;

    @Mock
    private AmbulanceEventPublisher eventPublisher;

    private StatusHistoryService statusHistoryService;
    private AmbulanceServiceImpl ambulanceService;

    @BeforeEach
    void setUp() {
        statusHistoryService = new StatusHistoryService(statusHistoryRepository);
        ambulanceService = new AmbulanceServiceImpl(
                ambulanceRepository, statusHistoryRepository, statusHistoryService, eventPublisher);
    }

    @Test
    void markOutOfServiceTransitionsFromAtHospitalAndRecordsHistory() {
        Ambulance amb = new Ambulance("AMB-01", "Ambulance unit 1");
        amb.setStatus(AmbulanceStatus.AT_HOSPITAL);
        when(ambulanceRepository.findById("AMB-01")).thenReturn(Optional.of(amb));
        when(ambulanceRepository.save(any(Ambulance.class))).thenAnswer(inv -> inv.getArgument(0));
        when(statusHistoryRepository.save(any(StatusHistory.class))).thenAnswer(inv -> inv.getArgument(0));

        AmbulanceResponse result = ambulanceService.markOutOfService("AMB-01");

        assertEquals(AmbulanceStatus.OUT_OF_SERVICE, result.status());
        verify(statusHistoryRepository).save(any(StatusHistory.class));
        verify(eventPublisher).publishAmbulanceUpdated(amb);
    }

    @Test
    void markOutOfServiceRejectsNonIdleAmbulance() {
        Ambulance amb = new Ambulance("AMB-01", "Ambulance unit 1");
        amb.setStatus(AmbulanceStatus.ON_EMERGENCY);
        when(ambulanceRepository.findById("AMB-01")).thenReturn(Optional.of(amb));

        assertThrows(InvalidStateException.class, () -> ambulanceService.markOutOfService("AMB-01"));
    }

    @Test
    void returnToServiceTransitionsFromOutOfServiceToAtHospital() {
        Ambulance amb = new Ambulance("AMB-02", "Ambulance unit 2");
        amb.setStatus(AmbulanceStatus.OUT_OF_SERVICE);
        when(ambulanceRepository.findById("AMB-02")).thenReturn(Optional.of(amb));
        when(ambulanceRepository.save(any(Ambulance.class))).thenAnswer(inv -> inv.getArgument(0));
        when(statusHistoryRepository.save(any(StatusHistory.class))).thenAnswer(inv -> inv.getArgument(0));

        AmbulanceResponse result = ambulanceService.returnToService("AMB-02");

        assertEquals(AmbulanceStatus.AT_HOSPITAL, result.status());
        verify(statusHistoryRepository).save(any(StatusHistory.class));
        verify(eventPublisher).publishAmbulanceUpdated(amb);
    }

    @Test
    void getHistoryValidatesLimitAndReturnsEntries() {
        Ambulance amb = new Ambulance("AMB-01", "Ambulance unit 1");
        StatusHistory entry = new StatusHistory(
                amb, null, AmbulanceStatus.AT_HOSPITAL, AmbulanceStatus.OUT_OF_SERVICE, Instant.now());
        entry.setId(10L);

        when(ambulanceRepository.existsById("AMB-01")).thenReturn(true);
        when(statusHistoryRepository.findByAmbulanceIdOrderByChangedAtDescIdDesc("AMB-01", PageRequest.of(0, 10)))
                .thenReturn(List.of(entry));

        List<StatusHistoryResponse> history = ambulanceService.getHistory("AMB-01", 10);
        assertEquals(1, history.size());
        assertEquals(AmbulanceStatus.OUT_OF_SERVICE, history.get(0).newStatus());

        assertThrows(ValidationException.class, () -> ambulanceService.getHistory("AMB-01", 0));
        when(ambulanceRepository.existsById("AMB-404")).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> ambulanceService.getHistory("AMB-404", 10));
    }
}

