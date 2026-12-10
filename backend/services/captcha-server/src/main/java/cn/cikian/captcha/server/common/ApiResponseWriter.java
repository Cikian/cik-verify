package cn.cikian.captcha.server.common;

import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * <p>
 * 过滤器异常响应写出工具：不依赖 MVC 异常处理器，保证签名/管理面鉴权失败也返回统一 JSON
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public final class ApiResponseWriter {

    private static final Logger log = LoggerFactory.getLogger(ApiResponseWriter.class);

    private ApiResponseWriter() {
    }

    public static void write(HttpServletResponse response, int httpStatus, int code, String message) {
        write(response, httpStatus, code, message, 0L);
    }

    public static void write(HttpServletResponse response, int httpStatus, int code, String message,
                             long retryAfterSeconds) {
        if (response.isCommitted()) {
            return;
        }
        response.setStatus(httpStatus);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        if (retryAfterSeconds > 0) {
            response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
        }
        try {
            response.getWriter().write(toJson(code, message));
            response.getWriter().flush();
        } catch (IOException e) {
            log.warn("写出错误响应失败: {}", e.getMessage());
        }
    }

    public static void write(HttpServletResponse response, ApiException exception) {
        write(response, exception.getErrorCode().getHttpStatus(), exception.getErrorCode().getCode(),
                exception.getMessage(), exception.getRetryAfterSeconds());
    }

    static String toJson(int code, String message) {
        return "{\"code\":" + code + ",\"msg\":\"" + escape(message) + "\",\"data\":null}";
    }

    static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}
