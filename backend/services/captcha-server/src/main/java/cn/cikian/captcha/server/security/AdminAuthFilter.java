package cn.cikian.captcha.server.security;

import cn.cikian.captcha.server.common.ApiResponseWriter;
import cn.cikian.captcha.server.common.ClientIpResolver;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.common.RequestContext;
import cn.cikian.captcha.server.config.CaptchaServerProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * <p>
 * 管理面鉴权：端口隔离 + IP 白名单 + 会话/静态 Token 校验。
 * 管理端 UI 通过用户名密码登录换取会话 token（X-Admin-Session）；
 * 旧静态 token（X-Admin-Token）保留给自动化脚本，两种方式并存。
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class AdminAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AdminAuthFilter.class);
    private static final String SESSION_HEADER = "X-Admin-Session";
    private static final String LEGACY_TOKEN_HEADER = "X-Admin-Token";
    private static final String LOGIN_PATH = "/admin/v1/auth/login";

    private final CaptchaServerProperties properties;
    private final ClientIpResolver clientIpResolver;
    private final AdminSessionService sessionService;

    public AdminAuthFilter(CaptchaServerProperties properties, ClientIpResolver clientIpResolver) {
        this(properties, clientIpResolver, new AdminSessionService(properties));
    }

    public AdminAuthFilter(CaptchaServerProperties properties, ClientIpResolver clientIpResolver,
                           AdminSessionService sessionService) {
        this.properties = properties;
        this.clientIpResolver = clientIpResolver;
        this.sessionService = sessionService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri == null || !uri.startsWith("/admin/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        CaptchaServerProperties.Admin admin = properties.getAdmin();
        if (!admin.isEnabled() || request.getLocalPort() != admin.getPort()) {
            ApiResponseWriter.write(response, 404, ErrorCode.INVALID_PARAM.getCode(), "接口不存在");
            return;
        }

        // 管理面响应不缓存；登录接口同样适用
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Pragma", "no-cache");
        response.setHeader("X-Content-Type-Options", "nosniff");

        String clientIp = clientIpResolver.resolve(request.getRemoteAddr(),
                request.getHeader("X-Forwarded-For"));
        if (!admin.getAllowedIps().isEmpty() && !ipAllowed(admin.getAllowedIps(), clientIp)) {
            log.warn("admin_api_forbidden path={} clientIp={}", path, clientIp);
            ApiResponseWriter.write(response, ErrorCode.ADMIN_FORBIDDEN.getHttpStatus(),
                    ErrorCode.ADMIN_FORBIDDEN.getCode(), ErrorCode.ADMIN_FORBIDDEN.getDefaultMessage());
            return;
        }

        request.setAttribute(RequestContext.CLIENT_IP, clientIp);

        // 登录接口免鉴权，但仍受端口隔离 + IP 白名单限制
        if (LOGIN_PATH.equals(path) || (LOGIN_PATH + "/").equals(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = readToken(request);
        Optional<AdminSessionService.SessionInfo> session = sessionService.validate(token);
        if (session.isEmpty()) {
            log.warn("admin_api_unauthorized path={} clientIp={}", path, clientIp);
            ApiResponseWriter.write(response, ErrorCode.ADMIN_UNAUTHORIZED.getHttpStatus(),
                    ErrorCode.ADMIN_UNAUTHORIZED.getCode(), ErrorCode.ADMIN_UNAUTHORIZED.getDefaultMessage());
            return;
        }
        request.setAttribute(RequestContext.ADMIN_USERNAME, session.get().username());
        request.setAttribute(RequestContext.ADMIN_SESSION_EXPIRES_AT, session.get().expiresAt());
        request.setAttribute(RequestContext.ADMIN_TOKEN, token);
        filterChain.doFilter(request, response);
    }

    private String readToken(HttpServletRequest request) {
        String sessionToken = request.getHeader(SESSION_HEADER);
        if (sessionToken != null && !sessionToken.isBlank()) {
            return sessionToken;
        }
        return request.getHeader(LEGACY_TOKEN_HEADER);
    }

    private boolean ipAllowed(List<String> cidrs, String clientIp) {
        for (String cidr : cidrs) {
            try {
                if (ClientIpResolver.Cidr.parse(cidr).contains(clientIp)) {
                    return true;
                }
            } catch (RuntimeException ignored) {
                // 启动时已校验
            }
        }
        return false;
    }
}
