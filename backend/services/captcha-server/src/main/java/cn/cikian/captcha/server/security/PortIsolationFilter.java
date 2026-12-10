package cn.cikian.captcha.server.security;

import cn.cikian.captcha.server.common.ApiResponseWriter;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.config.CaptchaServerProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * <p>
 * 端口隔离：管理端口只暴露 /admin/**，业务端口只暴露 /v1/** 与 /actuator/health
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class PortIsolationFilter extends OncePerRequestFilter {

    private final CaptchaServerProperties properties;

    public PortIsolationFilter(CaptchaServerProperties properties) {
        this.properties = properties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        int localPort = request.getLocalPort();
        CaptchaServerProperties.Admin admin = properties.getAdmin();
        boolean adminPort = admin.isEnabled() && localPort == admin.getPort();

        if (adminPort) {
            if (path != null && path.startsWith("/admin/")) {
                filterChain.doFilter(request, response);
                return;
            }
            notFound(response);
            return;
        }

        if (path != null && path.startsWith("/admin/")) {
            notFound(response);
            return;
        }
        if (isBusinessPath(path)) {
            filterChain.doFilter(request, response);
            return;
        }
        notFound(response);
    }

    private boolean isBusinessPath(String path) {
        if (path == null) {
            return false;
        }
        return path.startsWith("/v1/") || path.startsWith("/portal/")
                || path.startsWith("/api/captcha/")
                || path.startsWith("/actuator/health")
                || path.equals("/error") || path.startsWith("/error");
    }

    private void notFound(HttpServletResponse response) {
        ApiResponseWriter.write(response, 404, ErrorCode.INVALID_PARAM.getCode(), "接口不存在");
    }
}
