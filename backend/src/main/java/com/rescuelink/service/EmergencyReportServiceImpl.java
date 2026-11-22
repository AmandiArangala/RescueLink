package com.rescuelink.service;

import com.rescuelink.dto.CreateReportRequest;
import com.rescuelink.dto.EmergencyReportResponse;
import com.rescuelink.dto.FormOptionsResponse;
import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.entity.ReportStatus;
import com.rescuelink.exception.ResourceNotFoundException;
import com.rescuelink.repository.EmergencyReportRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implementation of EmergencyReportService handling report creation and lifecycle transitions.
 */
@Service
public class EmergencyReportServiceImpl implements EmergencyReportService {

    private final EmergencyReportRepository reportRepository;

    public EmergencyReportServiceImpl(EmergencyReportRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    @Override
    public FormOptionsResponse getFormOptions() {
        return null; 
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

        EmergencyReport saved = reportRepository.save(report);
        return EmergencyReportResponse.fromEntity(saved);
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

        report.setStatus(ReportStatus.RESOLVED);
        EmergencyReport updated = reportRepository.save(report);
        return EmergencyReportResponse.fromEntity(updated);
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
        return EmergencyReportResponse.fromEntity(updated);
    }
}
