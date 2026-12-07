package com.vasu.paymentservice.exception;

import com.vasu.paymentservice.dto.common.ErrorResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ErrorResponse handleNotFound(ResourceNotFoundException ex) {
        return ErrorResponse.builder().status(HttpStatus.NOT_FOUND.value()).message(ex.getMessage()).timestamp(LocalDateTime.now()).build();
    }

    @ExceptionHandler(UpstreamServiceException.class)
    @ResponseStatus(HttpStatus.BAD_GATEWAY)
    public ErrorResponse handleUpstreamService(UpstreamServiceException ex) {
        log.error("Payment request failed because an upstream service failed: {}", ex.getMessage(), ex);
        return ErrorResponse.builder().status(HttpStatus.BAD_GATEWAY.value())
                .message(ex.getMessage()).timestamp(LocalDateTime.now()).build();
    }

    @ExceptionHandler(DuplicatePaymentException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleDuplicate(DuplicatePaymentException ex) {
        return ErrorResponse.builder().status(HttpStatus.CONFLICT.value()).message(ex.getMessage()).timestamp(LocalDateTime.now()).build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleBadArgs(IllegalArgumentException ex) {
        return ErrorResponse.builder().status(HttpStatus.BAD_REQUEST.value()).message(ex.getMessage()).timestamp(LocalDateTime.now()).build();
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleIllegalState(IllegalStateException ex) {
        return ErrorResponse.builder().status(HttpStatus.CONFLICT.value()).message(ex.getMessage()).timestamp(LocalDateTime.now()).build();
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ErrorResponse handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.put(error.getField(), error.getDefaultMessage());
        }
        return ErrorResponse.builder().status(HttpStatus.BAD_REQUEST.value()).message("Validation failed").errors(errors).timestamp(LocalDateTime.now()).build();
    }


    @ExceptionHandler(DataIntegrityViolationException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public ErrorResponse handleDataIntegrityViolationException(DataIntegrityViolationException ex) {
        log.error("Database integrity violation: {}", ex.getMessage());
        if (ex.getMessage() != null && ex.getMessage().contains("duplicate")) {
            return ErrorResponse.builder().status(HttpStatus.CONFLICT.value())
                    .message("Duplicate entry. This resource already exists.")
                    .timestamp(LocalDateTime.now()).build();
        }
        return ErrorResponse.builder().status(HttpStatus.CONFLICT.value())
                .message("Data integrity constraint violated.")
                .timestamp(LocalDateTime.now()).build();
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ErrorResponse handleGeneric(Exception ex) {
        log.error("Unexpected error: {}", ex.getMessage(), ex);
        return ErrorResponse.builder().status(HttpStatus.INTERNAL_SERVER_ERROR.value())
                .message("An unexpected error occurred. Please try again later.")
                .timestamp(LocalDateTime.now()).build();
    }
}
