package cn.cikian.captcha.client;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * <p>
 * 下游项目接入配置
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "ck.captcha")
public class CaptchaClientProperties {

    private boolean enabled = true;
    private String serviceUrl;
    private String appId;
    private String appSecret;
    private int timeoutMillis = 3000;
    private boolean allowInsecureHttp = false;
    private Endpoints endpoints = new Endpoints();
    /** redis | memory（memory 仅本地开发） */
    private String ticketStore = "redis";
    private int ticketTtlSeconds = 120;
    private boolean ticketBindUa = true;
    /** 是否信任 X-Forwarded-For 取客户端 IP（仅当项目在可信代理后且已由代理覆盖该头时开启） */
    private boolean trustForwardedFor = false;

    /**
     * <p>
     * 下游自动注册的接口路径
     * </p>
     */
    @Getter
    @Setter
    public static class Endpoints {
        private String challengePath = "/api/captcha/challenge";
        private String verifyPath = "/api/captcha/verify";
    }

    public void validate() {
        if (serviceUrl == null || serviceUrl.isBlank()) {
            throw new IllegalStateException("ck.captcha.service-url 不能为空");
        }
        java.net.URI uri;
        try {
            uri = java.net.URI.create(serviceUrl.trim());
        } catch (RuntimeException e) {
            throw new IllegalStateException("ck.captcha.service-url 不是合法 URL");
        }
        String scheme = uri.getScheme();
        if (!"https".equalsIgnoreCase(scheme) && !allowInsecureHttp) {
            throw new IllegalStateException("ck.captcha.service-url 必须使用 https（本地开发可设置 allow-insecure-http=true）");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new IllegalStateException("ck.captcha.service-url 缺少 host");
        }
        if (uri.getQuery() != null || uri.getFragment() != null) {
            throw new IllegalStateException("ck.captcha.service-url 不允许包含 query/fragment");
        }
        if (appId == null || !appId.matches("^[a-z0-9][a-z0-9_-]{2,31}$")) {
            throw new IllegalStateException("ck.captcha.app-id 格式非法");
        }
        if (appSecret == null || appSecret.length() < 32) {
            throw new IllegalStateException("ck.captcha.app-secret 长度必须 >= 32");
        }
        if (timeoutMillis < 500 || timeoutMillis > 10000) {
            throw new IllegalStateException("ck.captcha.timeout-millis 必须在 500~10000 之间");
        }
        if (ticketTtlSeconds < 30 || ticketTtlSeconds > 3600) {
            throw new IllegalStateException("ck.captcha.ticket-ttl-seconds 必须在 30~3600 之间");
        }
        if (!"redis".equalsIgnoreCase(ticketStore) && !"memory".equalsIgnoreCase(ticketStore)) {
            throw new IllegalStateException("ck.captcha.ticket-store 只能是 redis 或 memory");
        }
        validateEndpoint(endpoints.getChallengePath(), "endpoints.challenge-path");
        validateEndpoint(endpoints.getVerifyPath(), "endpoints.verify-path");
    }

    private void validateEndpoint(String path, String field) {
        if (path == null || !path.startsWith("/") || path.contains("?") || path.contains("#")) {
            throw new IllegalStateException("ck.captcha." + field + " 必须是以 / 开头的路径");
        }
    }

    public String normalizedServiceUrl() {
        String url = serviceUrl.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }
}
