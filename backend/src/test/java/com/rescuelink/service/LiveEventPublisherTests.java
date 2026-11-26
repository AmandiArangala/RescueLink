package com.rescuelink.service;

import com.rescuelink.dto.AssignmentDtos.AssignmentResponse;
import com.rescuelink.dto.EmergencyReportResponse;
import com.rescuelink.entity.Ambulance;
import com.rescuelink.entity.Ambulance.AmbulanceStatus;
import com.rescuelink.entity.Assignment;
import com.rescuelink.entity.Assignment.AssignmentStatus;
import com.rescuelink.entity.EmergencyReport;
import com.rescuelink.entity.EmergencyType;
import com.rescuelink.event.ReportCreatedEvent;
import com.rescuelink.service.LiveEventPublisher.Alert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Which audience each domain event is sent to, and with what payload. */
@ExtendWith(MockitoExtension.class)
class LiveEventPublisherTests {

    @Mock
    private SseEventHub hub;

    private Assignment assignmentFor(String ambulanceId) {
        Ambulance ambulance = new Ambulance(ambulanceId, "Ambulance unit");
        ambulance.setStatus(AmbulanceStatus.ASSIGNED);
        EmergencyReport report = new EmergencyReport(EmergencyType.CARDIAC, "Main Gate", null, "0771234567");
        report.setId(12L);
        Assignment assignment = new Assignment();
        assignment.setId(7L);
        assignment.setAmbulance(ambulance);
        assignment.setReport(report);
        assignment.setStatus(AssignmentStatus.AWAITING_RESPONSE);
        return assignment;
    }

    @Test
    void assignmentUpdateGoesToDispatchersAndThatOperator() {
        new LiveEventPublisher(hub).publishAssignmentUpdated(assignmentFor("AMB-02"));

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(hub).toDispatchersAndOperator(eq("AMB-02"), eq("assignment.updated"), payload.capture());
        assertEquals(7L, ((AssignmentResponse) payload.getValue()).id());
    }

    @Test
    void ambulanceUpdateGoesToDispatchersAndThatOperator() {
        new LiveEventPublisher(hub).publishAmbulanceUpdated(new Ambulance("AMB-03", "Ambulance unit 3"));

        verify(hub).toDispatchersAndOperator(eq("AMB-03"), eq("ambulance.updated"), any());
    }

    @Test
    void alertGoesToDispatchersWithCodeAndMessage() {
        new LiveEventPublisher(hub).publishAlert("AMBULANCE_UNREACHABLE", "AMB-03 missed 3 heartbeats");

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(hub).toDispatchers(eq("alert"), payload.capture());
        Alert alert = (Alert) payload.getValue();
        assertEquals("AMBULANCE_UNREACHABLE", alert.code());
        assertEquals("AMB-03 missed 3 heartbeats", alert.message());
    }

    @Test
    void newReportGoesToDispatchers() {
        EmergencyReportResponse report = mock(EmergencyReportResponse.class);

        new LiveEventPublisher(hub).onReportCreated(new ReportCreatedEvent(report));

        verify(hub).toDispatchers("report.created", report);
    }

    @Test
    void aFailingHubNeverBreaksTheCaller() {
        doThrow(new IllegalStateException("boom")).when(hub)
                .toDispatchersAndOperator(any(), any(), any());

        // Must not throw: the assignment change already committed.
        new LiveEventPublisher(hub).publishAssignmentUpdated(assignmentFor("AMB-01"));
    }
}
