package cn.cikian.captcha.server.security;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ApiResponseWriter;
import cn.cikian.captcha.server.common.ClientIpResolver;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.common.RequestContext;
import cn.cikian.captcha.server.config.AppDefinition;
import cn.cikian.captcha.server.config.AppRegistry;
import cn.cikian.captcha.server.config.CaptchaServerProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * <p>
 * /v1/** 的 HMAC 鉴权过滤器：先验签、再校验 IP 与 nonce，避免未认证请求写入 Redis
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class HmacAuthFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(HmacAuthFilter.class);

    private static final Pattern APP_ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]{2,31}$");
    private static final Pattern NONCE_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");

    private final AppRegistry appRegistry;
    private final CaptchaServerProperties properties;
    private final ClientIpResolver clientIpResolver;
    private final NonceStore nonceStore;
    private final Clock clock;

    public HmacAuthFilter(AppRegistry appRegistry, CaptchaServerProperties properties,
                          ClientIpResolver clientIpResolver, NonceStore nonceStore, Clock clock) {
        this.appRegistry = appRegistry;
        this.properties = properties;
        this.clientIpResolver = clientIpResolver;
        this.nonceStore = nonceStore;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri == null || !uri.startsWith("/v1/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long start = System.currentTimeMillis();
        String appId = null;
        String path = request.getRequestURI();
        try {
            if (!"POST".equalsIgnoreCase(request.getMethod())) {
                ApiResponseWriter.write(response, 405, ErrorCode.INVALID_PARAM.getCode(), "仅支持 POST");
                return;
            }
            String contentType = request.getContentType();
            if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("application/json")) {
                throw new ApiException(ErrorCode.INVALID_PARAM, "仅支持 application/json");
            }
            if (request.getContentLengthLong() > properties.getMaxBodyBytes()) {
                throw new ApiException(ErrorCode.INVALID_PARAM, "请求体过大");
            }

            appId = request.getHeader(RequestSignature.HEADER_APP_ID);
            String timestamp = request.getHeader(RequestSignature.HEADER_TIMESTAMP);
            String nonce = request.getHeader(RequestSignature.HEADER_NONCE);
            String signature = request.getHeader(RequestSignature.HEADER_SIGNATURE);
            if (appId == null || !APP_ID_PATTERN.matcher(appId).matches()
                    || timestamp == null || nonce == null || signature == null) {
                throw new ApiException(ErrorCode.UNAUTHORIZED, "签名校验失败");
            }
            if (!NONCE_PATTERN.matcher(nonce).matches()) {
                throw new ApiException(ErrorCode.UNAUTHORIZED, "签名校验失败");
            }

            long ts;
            try {
                ts = Long.parseLong(timestamp);
            } catch (NumberFormatException e) {
                throw new ApiException(ErrorCode.UNAUTHORIZED, "签名校验失败");
            }
            long nowSeconds = clock.instant().getEpochSecond();
            if (Math.abs(nowSeconds - ts) > properties.getTimestampWindowSeconds()) {
                throw new ApiException(ErrorCode.UNAUTHORIZED, "请求已过期");
            }

            AppDefinition app = appRegistry.find(appId).orElse(null);
            if (app == null || !app.isEnabled()) {
                throw new ApiException(ErrorCode.FORBIDDEN, "应用不可用");
            }

            CachedBodyHttpServletRequest cachedRequest =
                    new CachedBodyHttpServletRequest(request, properties.getMaxBodyBytes());
            String canonical = RequestSignature.canonical("POST",
                    RequestSignature.pathWithSortedQuery(request), timestamp, nonce, cachedRequest.getBody());
            String actualSignature = signature.toLowerCase();
            boolean signatureValid = false;
            for (String secret : app.validSecrets(clock.instant())) {
                if (RequestSignature.constantTimeEquals(
                        RequestSignature.hmacSha256Hex(secret, canonical), actualSignature)) {
                    signatureValid = true;
                }
            }
            if (!signatureValid) {
                throw new ApiException(ErrorCode.UNAUTHORIZED, "签名校验失败");
            }

            String clientIp = clientIpResolver.resolve(request.getRemoteAddr(),
                    request.getHeader("X-Forwarded-For"));
            if (!app.getAllowedIps().isEmpty() && !ipAllowed(app, clientIp)) {
                throw new ApiException(ErrorCode.FORBIDDEN, "IP 不允许");
            }

            boolean firstUse = nonceStore.acquire(appId, nonce,
                    Duration.ofSeconds(properties.getNonceTtlSeconds()));
            if (!firstUse) {
                throw new ApiException(ErrorCode.UNAUTHORIZED, "请求已失效");
            }

            request.setAttribute(RequestContext.APP_ID, appId);
            request.setAttribute(RequestContext.APP, app);
            request.setAttribute(RequestContext.CLIENT_IP, clientIp);
            filterChain.doFilter(cachedRequest, response);
            log.info("captcha_api appId={} path={} clientIp={} status={} costMs={}",
                    appId, path, clientIp, response.getStatus(), System.currentTimeMillis() - start);
        } catch (ApiException e) {
            log.warn("captcha_api_rejected appId={} path={} code={} msg={}",
                    appId, path, e.getErrorCode().getCode(), e.getMessage());
            ApiResponseWriter.write(response, e);
        } catch (Exception e) {
            log.error("captcha_api_error appId={} path={} error={}", appId, path, e.toString());
            ApiResponseWriter.write(response, ErrorCode.INTERNAL_ERROR.getHttpStatus(),
                    ErrorCode.INTERNAL_ERROR.getCode(), "内部错误");
        }
    }

    private boolean ipAllowed(AppDefinition app, String clientIp) {
        for (String cidr : app.getAllowedIps()) {
            try {
                if (ClientIpResolver.Cidr.parse(cidr).contains(clientIp)) {
                    return true;
                }
            } catch (RuntimeException ignored) {
                // 配置已在启动时校验，此处忽略异常按不允许处理
            }
        }
        return false;
    }
}
