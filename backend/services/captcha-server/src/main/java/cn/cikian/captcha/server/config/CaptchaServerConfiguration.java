package cn.cikian.captcha.server.config;

import cn.cikian.captcha.server.security.AdminAuthFilter;
import cn.cikian.captcha.server.security.HmacAuthFilter;
import cn.cikian.captcha.server.security.NonceStore;
import cn.cikian.captcha.server.security.PortIsolationFilter;
import cn.cikian.captcha.server.security.RedisNonceStore;
import cn.cikian.captcha.server.service.QuotaStore;
import cn.cikian.captcha.server.service.RedisQuotaStore;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import java.time.Clock;

/**
 * <p>
 * 服务端基础 Bean 装配：时钟、IP 解析、Redis 存储与安全过滤器顺序
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CaptchaServerProperties.class)
public class CaptchaServerConfiguration {

    @Bean
    public Clock captchaClock() {
        return Clock.systemDefaultZone();
    }

    @Bean
    public cn.cikian.captcha.server.common.ClientIpResolver clientIpResolver(
            CaptchaServerProperties properties) {
        return new cn.cikian.captcha.server.common.ClientIpResolver(properties.getTrustedProxies());
    }

    @Bean
    public NonceStore nonceStore() {
        return new RedisNonceStore();
    }

    @Bean
    public QuotaStore quotaStore(Clock clock) {
        return new RedisQuotaStore(clock);
    }

    @Bean
    public FilterRegistrationBean<PortIsolationFilter> portIsolationFilter(
            CaptchaServerProperties properties) {
        FilterRegistrationBean<PortIsolationFilter> registration =
                new FilterRegistrationBean<>(new PortIsolationFilter(properties));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.addUrlPatterns("/*");
        return registration;
    }

    @Bean
    public FilterRegistrationBean<HmacAuthFilter> hmacAuthFilter(
            AppRegistry appRegistry,
            CaptchaServerProperties properties,
            cn.cikian.captcha.server.common.ClientIpResolver clientIpResolver,
            NonceStore nonceStore,
            Clock clock) {
        FilterRegistrationBean<HmacAuthFilter> registration = new FilterRegistrationBean<>(
                new HmacAuthFilter(appRegistry, properties, clientIpResolver, nonceStore, clock));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        registration.addUrlPatterns("/v1/*");
        return registration;
    }

    @Bean
    public FilterRegistrationBean<AdminAuthFilter> adminAuthFilter(
            CaptchaServerProperties properties,
            cn.cikian.captcha.server.common.ClientIpResolver clientIpResolver,
            cn.cikian.captcha.server.security.AdminSessionService adminSessionService) {
        FilterRegistrationBean<AdminAuthFilter> registration = new FilterRegistrationBean<>(
                new AdminAuthFilter(properties, clientIpResolver, adminSessionService));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 20);
        registration.addUrlPatterns("/admin/*");
        return registration;
    }
}
