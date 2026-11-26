package com.rescuelink.controller;

import com.rescuelink.dto.AmbulanceDtos.AmbulanceResponse;
import com.rescuelink.dto.AmbulanceDtos.StatusHistoryResponse;
import com.rescuelink.entity.Ambulance.AmbulanceStatus;
import com.rescuelink.exception.ResourceNotFoundException;
import com.rescuelink.service.AmbulanceExceptions.InvalidStateException;
import com.rescuelink.service.AmbulanceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AmbulanceControllerTests {

    private MockMvc mockMvc;

    @Mock
    private AmbulanceService ambulanceService;

    @InjectMocks
    private AmbulanceController ambulanceController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(ambulanceController).build();
    }

    @Test
    void rejectsRequestsWithoutDispatcherRole() throws Exception {
        mockMvc.perform(get("/ambulances"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("FORBIDDEN_ROLE"));
    }

    @Test
    void listsAmbulancesForDispatcher() throws Exception {
        when(ambulanceService.listAmbulances()).thenReturn(List.of(
                new AmbulanceResponse("AMB-01", "WP-101", "Ambulance unit 1",
                        AmbulanceStatus.AT_HOSPITAL, true, Instant.now(), Instant.now())
        ));

        mockMvc.perform(get("/ambulances").header("X-Role", "DISPATCHER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("AMB-01"))
                .andExpect(jsonPath("$[0].reachable").value(true));
    }

    @Test
    void returnsNotFoundForUnknownAmbulance() throws Exception {
        when(ambulanceService.getAmbulance("AMB-99"))
                .thenThrow(new ResourceNotFoundException("Ambulance AMB-99 not found"));

        mockMvc.perform(get("/ambulances/AMB-99").header("X-Role", "DISPATCHER"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void returnsHistoryForAmbulance() throws Exception {
        when(ambulanceService.getHistory("AMB-01", 25)).thenReturn(List.of(
                new StatusHistoryResponse(1L, "AMB-01", null,
                        AmbulanceStatus.AT_HOSPITAL, AmbulanceStatus.OUT_OF_SERVICE, Instant.now())
        ));

        mockMvc.perform(get("/ambulances/AMB-01/history?limit=25").header("X-Role", "DISPATCHER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].newStatus").value("OUT_OF_SERVICE"));
    }

    @Test
    void outOfServiceAndReturnToServiceMapConflictsTo409() throws Exception {
        when(ambulanceService.markOutOfService("AMB-01"))
                .thenThrow(new InvalidStateException("Ambulance AMB-01 must be AT_HOSPITAL"));
        when(ambulanceService.returnToService("AMB-01"))
                .thenReturn(new AmbulanceResponse("AMB-01", null, "Ambulance unit 1",
                        AmbulanceStatus.AT_HOSPITAL, true, Instant.now(), Instant.now()));

        mockMvc.perform(post("/ambulances/AMB-01/out-of-service").header("X-Role", "DISPATCHER"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));

        mockMvc.perform(post("/ambulances/AMB-01/return-to-service").header("X-Role", "DISPATCHER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AT_HOSPITAL"));
    }
}

