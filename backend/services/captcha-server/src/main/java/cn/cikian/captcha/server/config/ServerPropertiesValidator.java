package cn.cikian.captcha.server.config;

import cn.cikian.captcha.server.common.ClientIpResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * <p>
 * 服务端配置启动校验：生产安全默认值、端口冲突、Token 强度、CIDR 合法性
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Component
public class ServerPropertiesValidator implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(ServerPropertiesValidator.class);

    private final CaptchaServerProperties properties;
    private final Environment environment;

    public ServerPropertiesValidator(CaptchaServerProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        requireRange("maxBodyBytes", properties.getMaxBodyBytes(), 1024, 10 * 1024 * 1024);
        requireRange("maxTrackPoints", properties.getMaxTrackPoints(), 1, 10000);
        requireRange("maxIdLength", properties.getMaxIdLength(), 16, 256);
        requireRange("timestampWindowSeconds", (int) properties.getTimestampWindowSeconds(), 30, 900);
        requireRange("nonceTtlSeconds", (int) properties.getNonceTtlSeconds(), 60, 3600);
        requireRange("maxApps", properties.getMaxApps(), 1, 10000);

        properties.setTrustedProxies(normalizeCidrs("trusted-proxies", properties.getTrustedProxies()));

        CaptchaServerProperties.ResourceStorage storage = properties.getResourceStorage();
        if (storage.getLocalDir() == null || storage.getLocalDir().isBlank()) {
            throw new IllegalStateException("captcha-server.resource-storage.local-dir 不能为空");
        }
        if (storage.getMaxUploadBytes() < 1024 || storage.getMaxUploadBytes() > 20 * 1024 * 1024) {
            throw new IllegalStateException("captcha-server.resource-storage.max-upload-bytes 必须在 1KB~20MB 之间");
        }
        CaptchaServerProperties.Oss oss = properties.getOss();
        if (oss.isEnabled()) {
            if (isBlank(oss.getEndpoint()) || isBlank(oss.getBucket())
                    || isBlank(oss.getAccessKey()) || isBlank(oss.getSecretKey())) {
                throw new IllegalStateException("OSS 已启用但 endpoint/bucket/access-key/secret-key 不完整");
            }
        }

        CaptchaServerProperties.Admin admin = properties.getAdmin();
        admin.setAllowedIps(normalizeCidrs("admin.allowed-ips", admin.getAllowedIps()));
        if (admin.isEnabled()) {
            boolean hasToken = admin.getToken() != null && !admin.getToken().isBlank();
            boolean hasCredentials = admin.getUsername() != null && !admin.getUsername().isBlank()
                    && admin.getPassword() != null && !admin.getPassword().isBlank();
            if (hasToken && admin.getToken().length() < 32) {
                throw new IllegalStateException("管理端已开启，captcha-server.admin.token 至少 32 字符");
            }
            if (!hasToken && !hasCredentials) {
                throw new IllegalStateException(
                        "管理端已开启：请配置 captcha-server.admin.username / admin.password"
                                + "（CAPTCHA_ADMIN_USERNAME / CAPTCHA_ADMIN_PASSWORD），"
                                + "或保留兼容的 admin.token");
            }
            if (hasCredentials) {
                String username = admin.getUsername().trim();
                if (username.length() < 3 || username.length() > 64) {
                    throw new IllegalStateException("管理端用户名长度必须在 3~64 之间");
                }
                if (admin.getPassword().length() < 8 || admin.getPassword().length() > 128) {
                    throw new IllegalStateException("管理端密码长度必须在 8~128 之间");
                }
            }
            if (hasCredentials && hasToken) {
                log.info("管理端登录方式：用户名密码（同时保留旧 Admin Token 兼容自动化脚本）");
            } else if (hasCredentials) {
                log.info("管理端登录方式：用户名密码");
            } else {
                log.warn("管理端仍在使用旧 Admin Token 登录，建议配置 username/password 并改为网页登录");
            }
            if (admin.getSessionTtlHours() < 1 || admin.getSessionTtlHours() > 168) {
                throw new IllegalStateException("captcha-server.admin.session-ttl-hours 必须在 1~168 之间");
            }
            if (admin.getLoginMaxAttempts() < 3 || admin.getLoginMaxAttempts() > 20) {
                throw new IllegalStateException("captcha-server.admin.login-max-attempts 必须在 3~20 之间");
            }
            if (admin.getLoginLockMinutes() < 1 || admin.getLoginLockMinutes() > 1440) {
                throw new IllegalStateException("captcha-server.admin.login-lock-minutes 必须在 1~1440 之间");
            }
            if (admin.getPort() < 1 || admin.getPort() > 65535) {
                throw new IllegalStateException("captcha-server.admin.port 非法: " + admin.getPort());
            }
            int serverPort = Integer.parseInt(environment.getProperty("server.port", "8080"));
            if (admin.getPort() == serverPort) {
                throw new IllegalStateException("管理端端口不能与业务端口相同");
            }
            if (admin.getAllowedIps().isEmpty()) {
                if (admin.isRequireIpAllowlist()) {
                    throw new IllegalStateException("管理端已要求 IP 白名单，但 allowed-ips 为空");
                }
                log.warn("管理端未配置 allowed-ips，建议在生产环境限制管理端口来源 IP");
            }
            if (admin.getBindAddress() == null || admin.getBindAddress().isBlank()) {
                log.warn("管理端未指定 bind-address，可能监听所有网卡，建议绑定内网地址");
            }
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private void requireRange(String name, int value, int min, int max) {
        if (value < min || value > max) {
            throw new IllegalStateException(name + " 必须在 " + min + "~" + max + " 之间，当前=" + value);
        }
    }

    private void validateCidr(String field, String value) {
        try {
            ClientIpResolver.Cidr.parse(value);
        } catch (RuntimeException e) {
            throw new IllegalStateException(field + " 配置非法: " + value);
        }
    }

    private List<String> normalizeCidrs(String field, List<String> values) {
        if (values == null) {
            return List.of();
        }
        List<String> result = new java.util.ArrayList<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            for (String part : value.split(",")) {
                String trimmed = part.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                validateCidr(field, trimmed);
                result.add(trimmed);
            }
        }
        return List.copyOf(result);
    }
}
