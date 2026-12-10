package cn.cikian.captcha.server.portal.web;

import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.portal.common.PortalApiException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * <p>
 * 门户异常处理：在通用异常处理之前兜住 PortalApiException，保留契约要求的 data
 * （4104.requiresCaptcha、4106.maxApps、4291.retryAfterSeconds），且不泄露堆栈
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class PortalExceptionHandler {

    @ExceptionHandler(PortalApiException.class)
    public ResponseEntity<ApiResponse<Object>> handlePortal(PortalApiException e) {
        ErrorCode errorCode = e.getErrorCode();
        HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl("no-store");
        headers.setPragma("no-cache");
        headers.set("X-Content-Type-Options", "nosniff");
        if (e.getRetryAfterSeconds() > 0) {
            headers.set("Retry-After", Long.toString(e.getRetryAfterSeconds()));
        }
        ApiResponse<Object> body = ApiResponse.of(errorCode.getCode(), e.getMessage(), e.getData());
        return new ResponseEntity<>(body, headers, HttpStatus.valueOf(errorCode.getHttpStatus()));
    }
}
