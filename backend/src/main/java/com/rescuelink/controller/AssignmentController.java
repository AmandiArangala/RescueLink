package com.rescuelink.controller;

import com.rescuelink.dto.ApiErrorResponse;
import com.rescuelink.dto.AssignmentDtos.AssignmentResponse;
import com.rescuelink.dto.AssignmentDtos.CreateAssignmentRequest;
import com.rescuelink.exception.ResourceNotFoundException;
import com.rescuelink.service.AssignmentExceptions.ConflictException;
import com.rescuelink.service.AssignmentExceptions.ForbiddenRoleException;
import com.rescuelink.service.AssignmentExceptions.ValidationException;
import com.rescuelink.service.AssignmentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Member 2 - REST API for secure dispatch (api-contract section 3).
 *
 * <p>All endpoints are dispatcher-only: the caller must send
 * {@code X-Role: DISPATCHER}. Errors are mapped to the api-contract section 11
 * envelope by the {@code @ExceptionHandler} methods below, so no shared global
 * handler needs to be edited.</p>
 */
@RestController
public class AssignmentController {

    private static final String ROLE_HEADER = "X-Role";
    private static final String DISPATCHER_ROLE = "DISPATCHER";

    private final AssignmentService assignmentService;

    public AssignmentController(AssignmentService assignmentService) {
        this.assignmentService = assignmentService;
    }

    @PostMapping("/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    public AssignmentResponse create(
            @RequestHeader(value = ROLE_HEADER, required = false) String role,
            @Valid @RequestBody CreateAssignmentRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        requireDispatcher(role);
        // Record who dispatched (the signed-in dispatcher from the verified token).
        return assignmentService.create(request, jwt != null ? jwt.getSubject() : null);
    }

    @GetMapping("/assignments")
    public List<AssignmentResponse> list(
            @RequestHeader(value = ROLE_HEADER, required = false) String role,
            @RequestParam(value = "active", required = false) Boolean active) {
        requireDispatcher(role);
        return assignmentService.list(Boolean.TRUE.equals(active));
    }

    @GetMapping("/assignments/{id}")
    public AssignmentResponse get(
            @RequestHeader(value = ROLE_HEADER, required = false) String role,
            @PathVariable Long id) {
        requireDispatcher(role);
        return assignmentService.get(id);
    }

    @GetMapping("/reports/{reportId}/assignments")
    public List<AssignmentResponse> historyForReport(
            @RequestHeader(value = ROLE_HEADER, required = false) String role,
            @PathVariable Long reportId) {
        requireDispatcher(role);
        return assignmentService.historyForReport(reportId);
    }

    private void requireDispatcher(String role) {
        if (!DISPATCHER_ROLE.equals(role)) {
            throw new ForbiddenRoleException("This action requires the DISPATCHER role");
        }
    }

    // ---- Local error mapping (api-contract section 11) --------------------

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiErrorResponse onInvalidBody(MethodArgumentNotValidException exception) {
        List<String> details = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .toList();
        return ApiErrorResponse.of("VALIDATION_FAILED", "Request validation failed", details);
    }

    @ExceptionHandler(ValidationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiErrorResponse onValidation(ValidationException exception) {
        return ApiErrorResponse.of("VALIDATION_FAILED", exception.getMessage());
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

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiErrorResponse> onConflict(ConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiErrorResponse.of(exception.getCode(), exception.getMessage()));
    }
}
