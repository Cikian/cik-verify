package cn.cikian.captcha.server.portal.security;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ApiResponseWriter;
import cn.cikian.captcha.server.common.ClientIpResolver;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.portal.common.PortalRequestContext;
import cn.cikian.captcha.server.portal.config.PortalProperties;
import cn.cikian.captcha.server.portal.domain.PortalUser;
import cn.cikian.captcha.server.portal.service.PortalSessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * <p>
 * /portal/** 鉴权过滤器：统一 no-store、Origin 校验、会话 Cookie 认证；
 * 公开接口不要求登录但仍校验 Origin 并记录客户端 IP
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public class PortalAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(PortalAuthFilter.class);

    /** 无需登录的门户接口（契约第 2 节） */
    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/portal/v1/meta",
            "/portal/v1/auth/email-code",
            "/portal/v1/auth/register",
            "/portal/v1/auth/login",
            "/portal/v1/auth/password/reset");

    private final PortalProperties properties;
    private final PortalSessionService sessionService;
    private final ClientIpResolver clientIpResolver;
    private final PortalOriginValidator originValidator;

    public PortalAuthFilter(PortalProperties properties, PortalSessionService sessionService,
                            ClientIpResolver clientIpResolver) {
        this.properties = properties;
        this.sessionService = sessionService;
        this.clientIpResolver = clientIpResolver;
        this.originValidator = new PortalOriginValidator(properties);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri == null || !uri.startsWith("/portal/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Pragma", "no-cache");
        response.setHeader("X-Content-Type-Options", "nosniff");

        String path = request.getRequestURI();
        try {
            originValidator.validate(request.getMethod(), request.getHeader("Origin"));
            String clientIp = clientIpResolver.resolve(request.getRemoteAddr(),
                    request.getHeader("X-Forwarded-For"));
            request.setAttribute(PortalRequestContext.ATTR_CLIENT_IP, clientIp);

            if (!isPublic(path)) {
                PortalSessionService.SessionContext context = sessionService.resolve(request)
                        .orElseThrow(() -> new ApiException(ErrorCode.PORTAL_UNAUTHORIZED,
                                ErrorCode.PORTAL_UNAUTHORIZED.getDefaultMessage()));
                PortalUser user = context.user();
                if (!user.isActive()) {
                    throw new ApiException(ErrorCode.ACCOUNT_DISABLED,
                            ErrorCode.ACCOUNT_DISABLED.getDefaultMessage());
                }
                request.setAttribute(PortalRequestContext.ATTR_USER, user);
                request.setAttribute(PortalRequestContext.ATTR_SESSION, context.session());
                request.setAttribute(PortalRequestContext.ATTR_TOKEN_HASH, context.tokenHash());
            }
            filterChain.doFilter(request, response);
        } catch (ApiException e) {
            log.warn("portal_api_rejected path={} method={} code={} msg={}", path,
                    request.getMethod(), e.getErrorCode().getCode(), e.getMessage());
            ApiResponseWriter.write(response, e);
        } catch (Exception e) {
            log.error("portal_api_error path={} error={}", path, e.toString());
            ApiResponseWriter.write(response, ErrorCode.INTERNAL_ERROR.getHttpStatus(),
                    ErrorCode.INTERNAL_ERROR.getCode(), "内部错误");
        }
    }

    private boolean isPublic(String path) {
        return path != null && PUBLIC_PATHS.contains(path);
    }
}
