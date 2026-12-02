package com.rescuelink.service;

import com.rescuelink.dto.CreateReportRequest;
import com.rescuelink.dto.EmergencyReportResponse;
import com.rescuelink.dto.FormOptionsResponse;
import com.rescuelink.dto.ReportLookupResponse;
import com.rescuelink.dto.ReportTrackingResponse;
import com.rescuelink.entity.ReportStatus;
import java.util.List;

/**
 * Service contract for managing emergency report submissions and lifecycle operations.
 * Matches docs/api-contract.md (Section 2).
 */
public interface EmergencyReportService {

    /**
     * Provide predefined emergency categories and campus dispatch locations.
     */
    FormOptionsResponse getFormOptions();

    /**
     * Create a new emergency report with PENDING status.
     */
    EmergencyReportResponse createReport(CreateReportRequest request);

    /**
     * List all reports, or filter by status if provided (newest first).
     */
    List<EmergencyReportResponse> getReports(ReportStatus status);

    /**
     * Retrieve a single report by ID.
     */
    EmergencyReportResponse getReportById(Long id);

    /**
     * Mark an IN_PROGRESS report as RESOLVED.
     */
    EmergencyReportResponse resolveReport(Long id);

    /**
     * Cancel a PENDING emergency report.
     */
    EmergencyReportResponse cancelReport(Long id);

    /**
     * Public lookup for an anonymous reporter: resolve a report by its tracking
     * token so they can follow its live status.
     */
    ReportTrackingResponse trackReport(String token);

    /**
     * Public "find my report" for a reporter on another device: returns the
     * tracking token when the reference (e.g. RPT-0071) and the phone number
     * both match. Any mismatch looks the same as an unknown report.
     */
    ReportLookupResponse findByReferenceAndPhone(String reference, String phone);
}
