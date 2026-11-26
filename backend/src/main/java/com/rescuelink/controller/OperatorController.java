package com.rescuelink.controller;

import com.rescuelink.dto.OperatorDtos;
import com.rescuelink.service.OperatorExceptions;
import com.rescuelink.service.OperatorService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.rescuelink.service.SseEventHub;

@RestController
public class OperatorController {
    private final OperatorService operatorService;
    private final SseEventHub events;

    public OperatorController(OperatorService operatorService, SseEventHub events) {
        this.operatorService = operatorService;
        this.events = events;
    }

    @GetMapping("/operator/{ambulanceId}/current")
    public OperatorDtos.CurrentResponse current(
            @PathVariable String ambulanceId,
            @RequestHeader(value = "X-Role", required = false) String role,
            @RequestHeader(value = "X-Ambulance-Id", required = false) String headerAmbulanceId) {
        requireOperator(role, ambulanceId, headerAmbulanceId);
        return operatorService.current(ambulanceId);
    }

    @PostMapping("/operator/{ambulanceId}/decision")
    public ResponseEntity<OperatorDtos.ActionResponse> decision(
            @PathVariable String ambulanceId,
            @RequestHeader(value = "X-Role", required = false) String role,
            @RequestHeader(value = "X-Ambulance-Id", required = false) String headerAmbulanceId,
            @RequestBody OperatorDtos.DecisionRequest request) {
        requireOperator(role, ambulanceId, headerAmbulanceId);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(operatorService.decision(ambulanceId, request));
    }

    @PostMapping("/operator/{ambulanceId}/status")
    public ResponseEntity<OperatorDtos.ActionResponse> status(
            @PathVariable String ambulanceId,
            @RequestHeader(value = "X-Role", required = false) String role,
            @RequestHeader(value = "X-Ambulance-Id", required = false) String headerAmbulanceId,
            @RequestBody OperatorDtos.StatusRequest request) {
        requireOperator(role, ambulanceId, headerAmbulanceId);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(operatorService.status(ambulanceId, request));
    }

    @GetMapping(path = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(
            @RequestParam("role") String role,
            @RequestParam(value = "ambulanceId", required = false) String ambulanceId,
            @RequestHeader(value = "X-Role", required = false) String signedInRole,
            @RequestHeader(value = "X-Ambulance-Id", required = false) String signedInAmbulanceId) {
        // X-Role / X-Ambulance-Id come from the verified login (RoleHeaderBridgeFilter),
        // so a user can only open the stream for their own role and ambulance.
        if (!"OPERATOR".equals(role) && !"DISPATCHER".equals(role)) {
            throw new OperatorExceptions.ApiException(HttpStatus.FORBIDDEN,
                    "FORBIDDEN_ROLE", "A valid SSE role is required");
        }
        if (!role.equals(signedInRole)
                || ("OPERATOR".equals(role) && (ambulanceId == null || !ambulanceId.equals(signedInAmbulanceId)))) {
            throw new OperatorExceptions.ApiException(HttpStatus.FORBIDDEN,
                    "FORBIDDEN_ROLE", "You can only subscribe to your own events");
        }
        return events.subscribe(role, ambulanceId);
    }

    private void requireOperator(String role, String pathAmbulanceId, String headerAmbulanceId) {
        if (!"OPERATOR".equals(role)
                || headerAmbulanceId == null
                || !headerAmbulanceId.equals(pathAmbulanceId)) {
            throw new OperatorExceptions.ApiException(HttpStatus.FORBIDDEN,
                    "FORBIDDEN_ROLE", "Operator role and matching ambulance ID are required");
        }
    }
}
