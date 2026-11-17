package com.rescuelink.controller;

import com.rescuelink.dto.OperatorDtos;
import com.rescuelink.service.OperatorExceptions;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.List;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(OperatorExceptions.ApiException.class)
    public ResponseEntity<OperatorDtos.ErrorResponse> handle(OperatorExceptions.ApiException exception) {
        OperatorDtos.ErrorResponse body = new OperatorDtos.ErrorResponse(
                exception.getCode(), exception.getMessage(), List.of(), Instant.now());
        return ResponseEntity.status(exception.getStatus()).body(body);
    }
}
