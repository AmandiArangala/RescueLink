package com.rescuelink.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rescuelink.dto.CreateReportRequest;
import com.rescuelink.dto.EmergencyReportResponse;
import com.rescuelink.dto.FormOptionsResponse;
import com.rescuelink.entity.EmergencyType;
import com.rescuelink.entity.ReportStatus;
import com.rescuelink.exception.ResourceNotFoundException;
import com.rescuelink.service.EmergencyReportService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Unit and slice tests for EmergencyReportController using MockMvc and Mockito.
 * Tests form options retrieval and POST /reports validation rules matching docs/api-contract.md.
 */
@ExtendWith(MockitoExtension.class)
class EmergencyReportControllerTests {

    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private EmergencyReportService reportService;

    @InjectMocks
    private EmergencyReportController reportController;

    private EmergencyReportResponse sampleResponse;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(reportController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        sampleResponse = new EmergencyReportResponse(
                1L,
                EmergencyType.ACCIDENT,
                "Main Gate, Galle Road",
                "Two cars collided",
                "+94771234567",
                ReportStatus.PENDING,
                Instant.now(),
                Instant.now(),
                "track-token-test"
        );
    }

    @Test
    void getFormOptions_shouldReturnOkWithFormOptions() throws Exception {
        FormOptionsResponse optionsResponse = new FormOptionsResponse(
                List.of(EmergencyType.values()),
                List.of("Main Gate, Galle Road", "University Medical Center")
        );
        when(reportService.getFormOptions()).thenReturn(optionsResponse);

        mockMvc.perform(get("/reports/form-options"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emergencyTypes").isArray())
                .andExpect(jsonPath("$.emergencyTypes", hasSize(EmergencyType.values().length)))
                .andExpect(jsonPath("$.predefinedLocations", hasSize(2)))
                .andExpect(jsonPath("$.predefinedLocations[0]").value("Main Gate, Galle Road"));

        verify(reportService).getFormOptions();
    }

    @Test
    void createReport_validPayload_shouldReturnCreatedAndLocationHeader() throws Exception {
        CreateReportRequest request = new CreateReportRequest(
                EmergencyType.ACCIDENT,
                "Main Gate, Galle Road",
                "Two cars collided",
                "+94771234567"
        );
        when(reportService.createReport(any(CreateReportRequest.class))).thenReturn(sampleResponse);

        mockMvc.perform(post("/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/reports/1"))
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.emergencyType").value("ACCIDENT"))
                .andExpect(jsonPath("$.locationText").value("Main Gate, Galle Road"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.reporterPhone").value("+94771234567"));

        verify(reportService).createReport(any(CreateReportRequest.class));
    }

    @Test
    void createReport_missingEmergencyType_shouldReturnBadRequestValidationFailed() throws Exception {
        String invalidJson = """
                {
                    "emergencyType": null,
                    "locationText": "Main Gate, Galle Road",
                    "description": "Two cars collided",
                    "reporterPhone": "+94771234567"
                }
                """;

        mockMvc.perform(post("/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.details[0]", containsString("Emergency type is required")));
    }

    @Test
    void createReport_blankLocationText_shouldReturnBadRequestValidationFailed() throws Exception {
        String invalidJson = """
                {
                    "emergencyType": "ACCIDENT",
                    "locationText": "   ",
                    "description": "Two cars collided",
                    "reporterPhone": "+94771234567"
                }
                """;

        mockMvc.perform(post("/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details").isArray());
    }

    @Test
    void createReport_invalidPhoneFormat_shouldReturnBadRequestValidationFailed() throws Exception {
        String invalidJson = """
                {
                    "emergencyType": "ACCIDENT",
                    "locationText": "Main Gate, Galle Road",
                    "description": "Two cars collided",
                    "reporterPhone": "invalid-phone"
                }
                """;

        mockMvc.perform(post("/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.details[0]", containsString("Invalid phone number format")));
    }

    @Test
    void createReport_blankPhone_shouldReturnBadRequestValidationFailed() throws Exception {
        String invalidJson = """
                {
                    "emergencyType": "ACCIDENT",
                    "locationText": "Main Gate, Galle Road",
                    "description": "Two cars collided",
                    "reporterPhone": ""
                }
                """;

        mockMvc.perform(post("/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details").isArray());
    }

    @Test
    void getReports_unfiltered_shouldReturnAllReports() throws Exception {
        when(reportService.getReports(null)).thenReturn(List.of(sampleResponse));

        mockMvc.perform(get("/reports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].emergencyType").value("ACCIDENT"))
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        verify(reportService).getReports(null);
    }

    @Test
    void getReports_filteredByStatus_shouldPassStatusToService() throws Exception {
        when(reportService.getReports(ReportStatus.PENDING)).thenReturn(List.of(sampleResponse));

        mockMvc.perform(get("/reports").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        verify(reportService).getReports(ReportStatus.PENDING);
    }

    @Test
    void getReports_emptyResult_shouldReturnEmptyArray() throws Exception {
        when(reportService.getReports(ReportStatus.RESOLVED)).thenReturn(List.of());

        mockMvc.perform(get("/reports").param("status", "RESOLVED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        verify(reportService).getReports(ReportStatus.RESOLVED);
    }

    @Test
    void getReportById_existingId_shouldReturnReport() throws Exception {
        when(reportService.getReportById(1L)).thenReturn(sampleResponse);

        mockMvc.perform(get("/reports/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.emergencyType").value("ACCIDENT"))
                .andExpect(jsonPath("$.locationText").value("Main Gate, Galle Road"))
                .andExpect(jsonPath("$.reporterPhone").value("+94771234567"))
                .andExpect(jsonPath("$.status").value("PENDING"));

        verify(reportService).getReportById(1L);
    }

    @Test
    void getReportById_notFound_shouldReturn404NotFound() throws Exception {
        when(reportService.getReportById(99L))
                .thenThrow(new ResourceNotFoundException("Emergency report not found with id: 99"));

        mockMvc.perform(get("/reports/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Emergency report not found with id: 99"));

        verify(reportService).getReportById(99L);
    }

    @Test
    void resolveReport_inProgress_shouldReturnOkAndResolvedStatus() throws Exception {
        EmergencyReportResponse resolvedResponse = new EmergencyReportResponse(
                1L,
                EmergencyType.ACCIDENT,
                "Main Gate, Galle Road",
                "Two cars collided",
                "+94771234567",
                ReportStatus.RESOLVED,
                Instant.now(),
                Instant.now(),
                "track-token-test"
        );
        when(reportService.resolveReport(1L)).thenReturn(resolvedResponse);

        mockMvc.perform(post("/reports/1/resolve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.status").value("RESOLVED"));

        verify(reportService).resolveReport(1L);
    }

    @Test
    void resolveReport_notInProgress_shouldReturn409ConflictInvalidState() throws Exception {
        when(reportService.resolveReport(1L)).thenThrow(
                new IllegalStateException("Only reports in IN_PROGRESS status can be resolved. Current status: PENDING")
        );

        mockMvc.perform(post("/reports/1/resolve"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"))
                .andExpect(jsonPath("$.message", containsString("Only reports in IN_PROGRESS status can be resolved")));

        verify(reportService).resolveReport(1L);
    }

    @Test
    void resolveReport_notFound_shouldReturn404NotFound() throws Exception {
        when(reportService.resolveReport(99L))
                .thenThrow(new ResourceNotFoundException("Emergency report not found with id: 99"));

        mockMvc.perform(post("/reports/99/resolve"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        verify(reportService).resolveReport(99L);
    }

    @Test
    void cancelReport_pending_shouldReturnOkAndCancelledStatus() throws Exception {
        EmergencyReportResponse cancelledResponse = new EmergencyReportResponse(
                1L,
                EmergencyType.ACCIDENT,
                "Main Gate, Galle Road",
                "Two cars collided",
                "+94771234567",
                ReportStatus.CANCELLED,
                Instant.now(),
                Instant.now(),
                "track-token-test"
        );
        when(reportService.cancelReport(1L)).thenReturn(cancelledResponse);

        mockMvc.perform(post("/reports/1/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        verify(reportService).cancelReport(1L);
    }

    @Test
    void cancelReport_notPending_shouldReturn409ConflictInvalidState() throws Exception {
        when(reportService.cancelReport(1L)).thenThrow(
                new IllegalStateException("Only PENDING emergency reports can be cancelled. Current status: ASSIGNED")
        );

        mockMvc.perform(post("/reports/1/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"))
                .andExpect(jsonPath("$.message", containsString("Only PENDING emergency reports can be cancelled")));

        verify(reportService).cancelReport(1L);
    }

    @Test
    void cancelReport_notFound_shouldReturn404NotFound() throws Exception {
        when(reportService.cancelReport(99L))
                .thenThrow(new ResourceNotFoundException("Emergency report not found with id: 99"));

        mockMvc.perform(post("/reports/99/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        verify(reportService).cancelReport(99L);
    }
}
