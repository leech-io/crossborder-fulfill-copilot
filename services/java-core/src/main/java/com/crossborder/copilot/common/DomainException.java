package com.crossborder.copilot.common;

/**
 * 纯领域业务异常（零 Spring / HTTP 框架依赖，由接口层 GlobalExceptionHandler 映射为 HTTP 状态码）。
 */
public class DomainException extends RuntimeException {

    private final String code;
    private final int httpStatusCode;

    public DomainException(String code, String message, int httpStatusCode) {
        super(message);
        this.code = code;
        this.httpStatusCode = httpStatusCode;
    }

    public static DomainException notFound(String message) {
        return new DomainException("NOT_FOUND", message, 404);
    }

    public static DomainException conflict(String message) {
        return new DomainException("CONFLICT", message, 409);
    }

    public static DomainException badRequest(String message) {
        return new DomainException("BAD_REQUEST", message, 400);
    }

    public String getCode() {
        return code;
    }

    public int getHttpStatusCode() {
        return httpStatusCode;
    }
}
