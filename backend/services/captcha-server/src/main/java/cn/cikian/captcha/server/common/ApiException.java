package cn.cikian.captcha.server.common;

/**
 * <p>
 * 服务端业务异常：只携带可安全返回给调用方的信息
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;
    private final long retryAfterSeconds;

    public ApiException(ErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultMessage());
    }

    public ApiException(ErrorCode errorCode, String message) {
        this(errorCode, message, 0L);
    }

    public ApiException(ErrorCode errorCode, String message, long retryAfterSeconds) {
        super(message);
        this.errorCode = errorCode;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }

    public static ApiException invalidParam(String message) {
        return new ApiException(ErrorCode.INVALID_PARAM, message);
    }

    public static ApiException internal(String message) {
        return new ApiException(ErrorCode.INTERNAL_ERROR, message);
    }
}
