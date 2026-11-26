package com.rescuelink.controller;

import com.rescuelink.dto.AmbulanceDtos.AmbulanceResponse;
import com.rescuelink.dto.AmbulanceDtos.StatusHistoryResponse;
import com.rescuelink.dto.ApiErrorResponse;
import com.rescuelink.exception.ResourceNotFoundException;
import com.rescuelink.service.AmbulanceExceptions.ForbiddenRoleException;
import com.rescuelink.service.AmbulanceExceptions.InvalidStateException;
import com.rescuelink.service.AmbulanceExceptions.ValidationException;
import com.rescuelink.service.AmbulanceService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

/**
 * Member 4 - REST API for ambulance fleet monitoring and availability management
 * (docs/api-contract.md Section 5).
 */
@RestController
@RequestMapping("/ambulances")
public class AmbulanceController {

    private static final String ROLE_HEADER = "X-Role";
    private static final String DISPATCHER_ROLE = "DISPATCHER";

    private final AmbulanceService ambulanceService;

    public AmbulanceController(AmbulanceService ambulanceService) {
        this.ambulanceService = ambulanceService;
    }

    @GetMapping
    public List<AmbulanceResponse> list(
            @RequestHeader(value = ROLE_HEADER, required = false) String role) {
        requireDispatcher(role);
        return ambulanceService.listAmbulances();
    }

    @GetMapping("/{id}")
    public AmbulanceResponse get(
            @RequestHeader(value = ROLE_HEADER, required = false) String role,
            @PathVariable String id) {
        requireDispatcher(role);
        return ambulanceService.getAmbulance(id);
    }

    @GetMapping("/{id}/history")
    public List<StatusHistoryResponse> history(
            @RequestHeader(value = ROLE_HEADER, required = false) String role,
            @PathVariable String id,
            @RequestParam(value = "limit", defaultValue = "50") int limit) {
        requireDispatcher(role);
        return ambulanceService.getHistory(id, limit);
    }

    @PostMapping("/{id}/out-of-service")
    public AmbulanceResponse markOutOfService(
            @RequestHeader(value = ROLE_HEADER, required = false) String role,
            @PathVariable String id) {
        requireDispatcher(role);
        return ambulanceService.markOutOfService(id);
    }

    @PostMapping("/{id}/return-to-service")
    public AmbulanceResponse returnToService(
            @RequestHeader(value = ROLE_HEADER, required = false) String role,
            @PathVariable String id) {
        requireDispatcher(role);
        return ambulanceService.returnToService(id);
    }

    private void requireDispatcher(String role) {
        if (!DISPATCHER_ROLE.equals(role)) {
            throw new ForbiddenRoleException("This action requires the DISPATCHER role");
        }
    }

    @ExceptionHandler(ValidationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiErrorResponse onValidation(ValidationException exception) {
        return ApiErrorResponse.of("VALIDATION_FAILED", exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiErrorResponse onTypeMismatch(MethodArgumentTypeMismatchException exception) {
        return ApiErrorResponse.of("VALIDATION_FAILED", "Invalid parameter: " + exception.getName());
    }

    @ExceptionHandler(ForbiddenRoleException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public ApiErrorResponse onForbidden(ForbiddenRoleException exception) {
        return ApiErrorResponse.of("FORBIDDEN_ROLE", exception.getMessage());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiErrorResponse onNotFound(ResourceNotFoundException exception) {
        return ApiErrorResponse.of("NOT_FOUND", exception.getMessage());
    }

    @ExceptionHandler(InvalidStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ApiErrorResponse onInvalidState(InvalidStateException exception) {
        return ApiErrorResponse.of("INVALID_STATE", exception.getMessage());
    }
}

