package com.rescuelink.service;

import com.rescuelink.dto.CreateReportRequest;
import com.rescuelink.dto.EmergencyReportResponse;
import com.rescuelink.dto.FormOptionsResponse;
import com.rescuelink.dto.ReportLookupResponse;
import com.rescuelink.dto.ReportTrackingResponse;
import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.entity.EmergencyType;
import com.rescuelink.entity.ReportStatus;
import com.rescuelink.event.ReportCreatedEvent;
import com.rescuelink.event.ReportUpdatedEvent;
import com.rescuelink.exception.ResourceNotFoundException;
import com.rescuelink.repository.AssignmentRepository;
import com.rescuelink.repository.EmergencyReportRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implementation of EmergencyReportService handling report creation and lifecycle transitions.
 * Publishes Spring application events for Member 5's SSE hub.
 */
@Service
public class EmergencyReportServiceImpl implements EmergencyReportService {

    private static final List<String> PREDEFINED_LOCATIONS = List.of(
            "Main Gate, Galle Road",
            "Faculty of Engineering Complex",
            "University Medical Center",
            "Hostel Village (Block A)",
            "Sports Grounds Pavilion",
            "Library Junction, Campus Rd"
    );

    private final EmergencyReportRepository reportRepository;
    private final AssignmentRepository assignmentRepository;
    private final ApplicationEventPublisher eventPublisher;

    public EmergencyReportServiceImpl(
            EmergencyReportRepository reportRepository,
            AssignmentRepository assignmentRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.reportRepository = reportRepository;
        this.assignmentRepository = assignmentRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public FormOptionsResponse getFormOptions() {
        return new FormOptionsResponse(List.of(EmergencyType.values()), PREDEFINED_LOCATIONS);
    }

    @Override
    @Transactional
    public EmergencyReportResponse createReport(CreateReportRequest request) {
        EmergencyReport report = new EmergencyReport(
                request.emergencyType(),
                request.locationText().trim(),
                request.description() != null ? request.description().trim() : null,
                request.reporterPhone().trim()
        );
        report.setStatus(ReportStatus.PENDING);
        report.setTrackingToken(UUID.randomUUID().toString().replace("-", ""));

        EmergencyReport saved = reportRepository.save(report);
        EmergencyReportResponse response = EmergencyReportResponse.fromEntity(saved);
        eventPublisher.publishEvent(new ReportCreatedEvent(response));
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public ReportTrackingResponse trackReport(String token) {
        EmergencyReport report = reportRepository.findByTrackingToken(token)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No report found for this tracking link"));
        boolean missionComplete = report.getStatus() == ReportStatus.IN_PROGRESS
                && assignmentRepository.existsByReportIdAndStatus(
                        report.getId(), Assignment.AssignmentStatus.COMPLETED);
        return ReportTrackingResponse.fromEntity(report, missionComplete);
    }

    @Override
    @Transactional(readOnly = true)
    public ReportLookupResponse findByReferenceAndPhone(String reference, String phone) {
        Long id = parseReference(reference);
        String wanted = normalizePhone(phone);
        return (id == null || wanted.isEmpty() ? java.util.Optional.<EmergencyReport>empty()
                : reportRepository.findById(id))
                .filter(report -> report.getTrackingToken() != null)
                .filter(report -> wanted.equals(normalizePhone(report.getReporterPhone())))
                .map(report -> new ReportLookupResponse(
                        "RPT-" + String.format("%04d", report.getId()), report.getTrackingToken()))
                // Same answer for "no such report" and "wrong phone", so the
                // lookup cannot be used to discover which reports exist.
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No report matches that reference and phone number"));
    }

    /** "RPT-0071", "rpt 71", "#71" or "71" -> 71; null if there is no number. */
    static Long parseReference(String reference) {
        if (reference == null) {
            return null;
        }
        String digits = reference.replaceAll("\\D", "");
        if (digits.isEmpty() || digits.length() > 12) {
            return null;
        }
        return Long.parseLong(digits);
    }

    /**
     * Digits only, with Sri Lankan numbers in one form: "+94 77 123 4567",
     * "0094771234567" and "077-123-4567" all become "0771234567".
     */
    static String normalizePhone(String phone) {
        if (phone == null) {
            return "";
        }
        String digits = phone.replaceAll("\\D", "");
        if (digits.startsWith("0094")) {
            digits = digits.substring(4);
        } else if (digits.startsWith("94") && digits.length() == 11) {
            digits = digits.substring(2);
        }
        if (digits.length() == 9) {
            digits = "0" + digits;
        }
        return digits;
    }

    @Override
    @Transactional(readOnly = true)
    public List<EmergencyReportResponse> getReports(ReportStatus status) {
        List<EmergencyReport> reports = (status != null)
                ? reportRepository.findByStatusOrderByReportedAtDesc(status)
                : reportRepository.findAllByOrderByReportedAtDesc();

        return reports.stream()
                .map(EmergencyReportResponse::fromEntity)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EmergencyReportResponse getReportById(Long id) {
        EmergencyReport report = reportRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Emergency report not found with id: " + id));

        return EmergencyReportResponse.fromEntity(report);
    }

    @Override
    @Transactional
    public EmergencyReportResponse resolveReport(Long id) {
        EmergencyReport report = reportRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Emergency report not found with id: " + id));

        if (report.getStatus() != ReportStatus.IN_PROGRESS) {
            throw new IllegalStateException(
                    "Only reports in IN_PROGRESS status can be resolved. Current status: " + report.getStatus()
            );
        }

        if (!assignmentRepository.existsByReportIdAndStatus(id, Assignment.AssignmentStatus.COMPLETED)) {
            throw new IllegalStateException(
                    "Report cannot be resolved until its assignment is COMPLETED"
            );
        }

        report.setStatus(ReportStatus.RESOLVED);
        EmergencyReport updated = reportRepository.save(report);
        EmergencyReportResponse response = EmergencyReportResponse.fromEntity(updated);
        eventPublisher.publishEvent(new ReportUpdatedEvent(response));
        return response;
    }

    @Override
    @Transactional
    public EmergencyReportResponse cancelReport(Long id) {
        EmergencyReport report = reportRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Emergency report not found with id: " + id));

        if (report.getStatus() != ReportStatus.PENDING) {
            throw new IllegalStateException(
                    "Only PENDING emergency reports can be cancelled. Current status: " + report.getStatus()
            );
        }

        report.setStatus(ReportStatus.CANCELLED);
        EmergencyReport updated = reportRepository.save(report);
        EmergencyReportResponse response = EmergencyReportResponse.fromEntity(updated);
        eventPublisher.publishEvent(new ReportUpdatedEvent(response));
        return response;
    }
}
