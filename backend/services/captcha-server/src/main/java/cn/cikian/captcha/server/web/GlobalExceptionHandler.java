package cn.cikian.captcha.server.web;

import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * <p>
 * 统一异常处理：所有异常转换为稳定业务码，绝不返回堆栈
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse<Void>> handleApi(ApiException e) {
        return build(e.getErrorCode(), e.getMessage(), e.getRetryAfterSeconds());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class, BindException.class})
    public ResponseEntity<ApiResponse<Void>> handleBadRequest(Exception e) {
        return build(ErrorCode.INVALID_PARAM, "请求参数非法", 0);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotFound(NoResourceFoundException e) {
        return build(ErrorCode.INVALID_PARAM, "接口不存在", 0, HttpStatus.NOT_FOUND.value());
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethod(HttpRequestMethodNotSupportedException e) {
        return build(ErrorCode.INVALID_PARAM, "请求方法不支持", 0, HttpStatus.METHOD_NOT_ALLOWED.value());
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMediaType(HttpMediaTypeNotSupportedException e) {
        return build(ErrorCode.INVALID_PARAM, "Content-Type 不支持", 0, HttpStatus.UNSUPPORTED_MEDIA_TYPE.value());
    }

    /**
     * multipart 容器级超限（单文件 >50MB 或整包 >60MB）：返回 413，而不是落入 5000 内部错误。
     * 批量上传的“单文件业务上限 5MB / 整批 50MB”由服务层逐文件校验，返回逐文件结果。
     */
    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSize(
            org.springframework.web.multipart.MaxUploadSizeExceededException e) {
        log.warn("upload_rejected reason=max_upload_size_exceeded");
        return build(ErrorCode.INVALID_PARAM, "上传内容超过大小限制", 0, HttpStatus.PAYLOAD_TOO_LARGE.value());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnknown(Exception e) {
        log.error("unhandled_exception type={} message={}", e.getClass().getName(), e.getMessage());
        return build(ErrorCode.INTERNAL_ERROR, "内部错误", 0);
    }

    private ResponseEntity<ApiResponse<Void>> build(ErrorCode errorCode, String message, long retryAfterSeconds) {
        return build(errorCode, message, retryAfterSeconds, errorCode.getHttpStatus());
    }

    private ResponseEntity<ApiResponse<Void>> build(ErrorCode errorCode, String message,
                                                    long retryAfterSeconds, int httpStatus) {
        HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl("no-store");
        headers.set("X-Content-Type-Options", "nosniff");
        if (retryAfterSeconds > 0) {
            headers.set("Retry-After", Long.toString(retryAfterSeconds));
        }
        ApiResponse<Void> body = ApiResponse.of(errorCode.getCode(),
                message == null ? errorCode.getDefaultMessage() : message, null);
        return new ResponseEntity<>(body, headers, HttpStatus.valueOf(httpStatus));
    }
}
