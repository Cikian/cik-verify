package cn.cikian.captcha.server.portal.common;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;

import java.util.Map;

/**
 * <p>
 * 门户业务异常：在通用错误码之外携带可安全返回给浏览器的 data（如 requiresCaptcha/maxApps）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public class PortalApiException extends ApiException {

    private final transient Object data;

    public PortalApiException(ErrorCode errorCode, String message, Object data) {
        super(errorCode, message);
        this.data = data;
    }

    public PortalApiException(ErrorCode errorCode, String message, long retryAfterSeconds, Object data) {
        super(errorCode, message, retryAfterSeconds);
        this.data = data;
    }

    public Object getData() {
        return data;
    }

    public static PortalApiException captchaRequired() {
        return new PortalApiException(ErrorCode.CAPTCHA_REQUIRED,
                ErrorCode.CAPTCHA_REQUIRED.getDefaultMessage(), Map.of("requiresCaptcha", true));
    }

    public static PortalApiException appLimitReached(int maxApps) {
        return new PortalApiException(ErrorCode.APP_LIMIT_REACHED,
                ErrorCode.APP_LIMIT_REACHED.getDefaultMessage(), Map.of("maxApps", maxApps));
    }

    public static PortalApiException rateLimited(String message, long retryAfterSeconds) {
        long retry = Math.max(1L, retryAfterSeconds);
        return new PortalApiException(ErrorCode.RATE_LIMITED, message, retry,
                Map.of("retryAfterSeconds", retry));
    }

    public static PortalApiException accountLocked(long remainingMinutes) {
        long minutes = Math.max(1L, remainingMinutes);
        return new PortalApiException(ErrorCode.ACCOUNT_LOCKED,
                "尝试次数过多，账号已临时锁定，请 " + minutes + " 分钟后再试", null);
    }
}
