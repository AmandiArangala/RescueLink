package com.rescuelink.controller;

import com.rescuelink.dto.FormOptionsResponse;
import com.rescuelink.service.EmergencyReportService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for emergency report management.
 * Context path /api is defined in application.properties (server.servlet.context-path=/api).
 * Endpoints live under /api/reports. Matches docs/api-contract.md (Section 2).
 */
@RestController
@RequestMapping("/reports")
public class EmergencyReportController {

    private final EmergencyReportService reportService;

    public EmergencyReportController(EmergencyReportService reportService) {
        this.reportService = reportService;
    }

    /**
     * Provide supported emergency categories and predefined dispatch locations.
     * GET /api/reports/form-options
     */
    @GetMapping("/form-options")
    public ResponseEntity<FormOptionsResponse> getFormOptions() {
        return ResponseEntity.ok(reportService.getFormOptions());
    }
}
