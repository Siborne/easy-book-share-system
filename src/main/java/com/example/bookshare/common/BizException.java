package com.example.bookshare.common;

/**
 * 业务异常：由 Service 层抛出，GlobalExceptionHandler 统一转提示。
 */
public class BizException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ResultCode code;

    public BizException(String message) {
        this(ResultCode.ERROR, message);
    }

    public BizException(ResultCode code, String message) {
        super(message);
        this.code = code;
    }

    public ResultCode getCode() {
        return code;
    }
}
