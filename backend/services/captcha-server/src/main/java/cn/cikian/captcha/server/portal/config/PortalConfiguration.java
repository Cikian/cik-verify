package cn.cikian.captcha.server.portal.config;

import cn.cikian.captcha.server.common.ClientIpResolver;
import cn.cikian.captcha.server.portal.security.PortalAuthFilter;
import cn.cikian.captcha.server.portal.security.PortalCaptchaHeadersFilter;
import cn.cikian.captcha.server.portal.security.PortalPasswordHasher;
import cn.cikian.captcha.server.portal.service.PortalSessionService;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * <p>
 * 客户门户装配：注册 PortalProperties 与 PortalAuthFilter（顺序在端口隔离之后）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PortalProperties.class)
public class PortalConfiguration {

    @Bean
    public PortalPasswordHasher portalPasswordHasher() {
        return new PortalPasswordHasher();
    }

    /**
     * 门户鉴权过滤器：仅作用于 /portal/*，排在端口隔离（HIGHEST_PRECEDENCE）之后
     */
    @Bean
    public FilterRegistrationBean<PortalAuthFilter> portalAuthFilter(
            PortalProperties properties,
            PortalSessionService sessionService,
            ClientIpResolver clientIpResolver) {
        FilterRegistrationBean<PortalAuthFilter> registration = new FilterRegistrationBean<>(
                new PortalAuthFilter(properties, sessionService, clientIpResolver));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 30);
        registration.addUrlPatterns("/portal/*");
        return registration;
    }

    /**
     * 线上验证码代理响应头：no-store + nosniff
     */
    @Bean
    public FilterRegistrationBean<PortalCaptchaHeadersFilter> portalCaptchaHeadersFilter() {
        FilterRegistrationBean<PortalCaptchaHeadersFilter> registration =
                new FilterRegistrationBean<>(new PortalCaptchaHeadersFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 40);
        registration.addUrlPatterns("/api/captcha/*");
        return registration;
    }

    /**
     * 启动期校验：开放注册时必须配置验证码 HMAC 密钥，避免上线后发送验证码才失败
     */
    @Bean
    public PortalPropertiesValidator portalPropertiesValidator(PortalProperties properties) {
        return new PortalPropertiesValidator(properties);
    }

    public record PortalPropertiesValidator(PortalProperties properties) {

        public PortalPropertiesValidator {
            if (properties.isRegistrationEnabled()) {
                String secret = properties.getEmailCode().getSecret();
                if (secret == null || secret.length() < 32) {
                    throw new IllegalStateException(
                            "portal.email-code.secret（PORTAL_EMAIL_CODE_SECRET）必须配置为至少 32 字符");
                }
            }
            String baseUrl = properties.getPublicBaseUrl();
            if (baseUrl != null && baseUrl.toLowerCase(java.util.Locale.ROOT).startsWith("https://")) {
                if (!properties.isOriginCheck()) {
                    throw new IllegalStateException(
                            "HTTPS 门户必须开启 portal.origin-check（PORTAL_ORIGIN_CHECK=true）");
                }
                if (!properties.isCookieSecure()) {
                    throw new IllegalStateException(
                            "HTTPS 门户必须开启 portal.cookie-secure（PORTAL_COOKIE_SECURE=true）");
                }
            }
        }
    }
}
