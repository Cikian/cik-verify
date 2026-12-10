package cn.cikian.captcha.server.portal.security;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.portal.config.PortalProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * <p>
 * 门户 CSRF 防护：非 GET 请求的 Origin 必须命中允许列表（未配置时取 portal.public-base-url 的 origin）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public class PortalOriginValidator {

    private static final Logger log = LoggerFactory.getLogger(PortalOriginValidator.class);

    private final boolean enabled;
    private final Set<String> allowedOrigins;

    public PortalOriginValidator(PortalProperties properties) {
        this.enabled = properties.isOriginCheck();
        this.allowedOrigins = buildAllowedOrigins(properties);
        if (enabled && allowedOrigins.isEmpty()) {
            log.warn("portal.origin-check 已开启但未配置任何可用 Origin（portal.allowed-origins / portal.public-base-url），"
                    + "所有状态变更请求都会被拒绝");
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Set<String> getAllowedOrigins() {
        return allowedOrigins;
    }

    /**
     * 校验请求来源；GET/HEAD 不校验，其余方法缺失 Origin 视为不通过
     */
    public void validate(String method, String origin) {
        if (!enabled) {
            return;
        }
        if (method == null || "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method)) {
            return;
        }
        String normalized = normalizeOrigin(origin);
        if (normalized == null || !allowedOrigins.contains(normalized)) {
            throw ApiException.invalidParam("请求来源校验失败");
        }
    }

    static Set<String> buildAllowedOrigins(PortalProperties properties) {
        Set<String> result = new LinkedHashSet<>();
        String configured = properties.getAllowedOrigins();
        if (configured != null) {
            for (String part : configured.split(",")) {
                String normalized = normalizeOrigin(part);
                if (normalized != null) {
                    result.add(normalized);
                }
            }
        }
        if (result.isEmpty()) {
            String fromBase = normalizeOrigin(properties.getPublicBaseUrl());
            if (fromBase != null) {
                result.add(fromBase);
            }
        }
        return Set.copyOf(result);
    }

    /**
     * 规范化 origin：scheme://host[:port]，非法返回 null
     */
    static String normalizeOrigin(String origin) {
        if (origin == null || origin.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(origin.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) {
                return null;
            }
            String lowerScheme = scheme.toLowerCase(Locale.ROOT);
            if (!"http".equals(lowerScheme) && !"https".equals(lowerScheme)) {
                return null;
            }
            int port = uri.getPort();
            return lowerScheme + "://" + host.toLowerCase(Locale.ROOT)
                    + (port == -1 ? "" : ":" + port);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
