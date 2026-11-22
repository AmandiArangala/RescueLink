package com.rescuelink.service;

import com.rescuelink.dto.CreateReportRequest;
import com.rescuelink.dto.EmergencyReportResponse;
import com.rescuelink.dto.FormOptionsResponse;
import com.rescuelink.entity.ReportStatus;
import com.rescuelink.repository.EmergencyReportRepository;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Implementation of EmergencyReportService.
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
    public EmergencyReportResponse createReport(CreateReportRequest request) {
        return null; 

    @Override
    public List<EmergencyReportResponse> getReports(ReportStatus status) {
        return null;
    }

    @Override
    public EmergencyReportResponse getReportById(Long id) {
        return null;
    }

    @Override
    public EmergencyReportResponse resolveReport(Long id) {
        return null;
    }

    @Override
    public EmergencyReportResponse cancelReport(Long id) {
        return null;
    }
}
