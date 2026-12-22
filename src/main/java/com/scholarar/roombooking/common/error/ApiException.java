package com.scholarar.roombooking.common.error;

// A business rule failed; later turned into a ProblemDetail response (A22).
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
