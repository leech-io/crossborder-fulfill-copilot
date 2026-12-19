package com.crossborder.copilot.common;

import org.springframework.http.HttpStatus;

public class DomainException extends RuntimeException {

    private final String code;
    private final HttpStatus status;

    public DomainException(String code, String message, HttpStatus status) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public static DomainException notFound(String message) {
        return new DomainException("NOT_FOUND", message, HttpStatus.NOT_FOUND);
    }

    public static DomainException conflict(String message) {
        return new DomainException("CONFLICT", message, HttpStatus.CONFLICT);
    }

    public static DomainException badRequest(String message) {
        return new DomainException("BAD_REQUEST", message, HttpStatus.BAD_REQUEST);
    }

    public String getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
