package com.scholarar.roombooking.common.error;

/**
 * Thrown when a business rule fails. Later, GlobalExceptionHandler turns it into a
 * ProblemDetail response with the right HTTP status and "code" (A22).
 */
public class ApiException extends RuntimeException {

    private final ErrorCode code;

    public ApiException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode getCode() {
        return code;
    }
}
