package com.rescuelink.controller;

import com.rescuelink.dto.CreateReportRequest;
import com.rescuelink.dto.EmergencyReportResponse;
import com.rescuelink.dto.FormOptionsResponse;
import com.rescuelink.dto.ReportLookupRequest;
import com.rescuelink.dto.ReportLookupResponse;
import com.rescuelink.dto.ReportTrackingResponse;
import com.rescuelink.entity.ReportStatus;
import com.rescuelink.service.EmergencyReportService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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

    /**
     * Public emergency report submission.
     * Returns 201 Created with report details in PENDING status.
     * POST /api/reports
     */
    @PostMapping
    public ResponseEntity<EmergencyReportResponse> createReport(
            @Valid @RequestBody CreateReportRequest request
    ) {
        EmergencyReportResponse response = reportService.createReport(request);
        URI location = URI.create("/api/reports/" + response.id());
        return ResponseEntity.created(location).body(response);
    }

    /**
     * Public report tracking for the anonymous reporter.
     * GET /api/reports/track/{token}
     */
    @GetMapping("/track/{token}")
    public ResponseEntity<ReportTrackingResponse> trackReport(@PathVariable String token) {
        return ResponseEntity.ok(reportService.trackReport(token));
    }

    /**
     * Public "find my report" from any device: the report reference plus the
     * phone number used to report it returns the tracking token.
     * POST /api/reports/track/lookup  {"reference":"RPT-0071","phone":"0771234567"}
     * Rate-limited per client like report submission.
     */
    @PostMapping("/track/lookup")
    public ResponseEntity<ReportLookupResponse> lookupReport(@Valid @RequestBody ReportLookupRequest request) {
        return ResponseEntity.ok(reportService.findByReferenceAndPhone(request.reference(), request.phone()));
    }

    /**
     * List emergency reports, optionally filtered by status (e.g. status=PENDING).
     * Ordered chronologically descending.
     * GET /api/reports[?status=PENDING]
     */
    @GetMapping
    public ResponseEntity<List<EmergencyReportResponse>> getReports(
            @RequestParam(required = false) ReportStatus status
    ) {
        return ResponseEntity.ok(reportService.getReports(status));
    }

    /**
     * View details of a single report by ID.
     * GET /api/reports/{id}
     */
    @GetMapping("/{id}")
    public ResponseEntity<EmergencyReportResponse> getReportById(@PathVariable Long id) {
        return ResponseEntity.ok(reportService.getReportById(id));
    }

    /**
     * Resolve an IN_PROGRESS emergency report after its assignment is completed.
     * POST /api/reports/{id}/resolve
     */
    @PostMapping("/{id}/resolve")
    public ResponseEntity<EmergencyReportResponse> resolveReport(@PathVariable Long id) {
        return ResponseEntity.ok(reportService.resolveReport(id));
    }

    /**
     * Cancel a PENDING emergency report.
     * POST /api/reports/{id}/cancel
     */
    @PostMapping("/{id}/cancel")
    public ResponseEntity<EmergencyReportResponse> cancelReport(@PathVariable Long id) {
        return ResponseEntity.ok(reportService.cancelReport(id));
    }
}
