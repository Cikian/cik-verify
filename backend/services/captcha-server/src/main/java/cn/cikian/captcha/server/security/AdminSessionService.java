package cn.cikian.captcha.server.security;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.config.CaptchaServerProperties;
import cn.cikian.crydis.service.Crydis;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * <p>
 * 管理端登录会话：用户名/密码校验、一次性随机会话 token（Redis + TTL）、
 * 登录失败限流；同时兼容旧静态 Admin Token（自动化脚本）。
 * </p>
 *
 * <p>管理端 UI 不再要求用户记忆或粘贴 Token，登录成功后拿到的会话 token
 * 只保存在 sessionStorage，关闭标签页即失效。</p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/20
 */
@Service
public class AdminSessionService {

    private static final String SESSION_KEY_PREFIX = "captcha:admin:session:";
    private static final String FAIL_KEY_PREFIX = "captcha:admin:login:fail:";
    private static final int TOKEN_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();

    private final CaptchaServerProperties properties;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public AdminSessionService(CaptchaServerProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * 测试/非 Spring 场景使用的构造器（系统时钟）
     */
    public AdminSessionService(CaptchaServerProperties properties) {
        this(properties, Clock.systemDefaultZone());
    }

    public boolean loginConfigured() {
        CaptchaServerProperties.Admin admin = properties.getAdmin();
        return admin.getUsername() != null && !admin.getUsername().isBlank()
                && admin.getPassword() != null && !admin.getPassword().isBlank();
    }

    /**
     * 用户名密码登录：成功返回会话 token（只返回一次），失败抛 4011 / 4291
     */
    public LoginResult login(String username, String password, String clientIp) {
        CaptchaServerProperties.Admin admin = properties.getAdmin();
        if (!loginConfigured()) {
            throw new ApiException(ErrorCode.ADMIN_UNAUTHORIZED, "管理端未配置用户名密码登录");
        }
        String normalizedUsername = username == null ? "" : username.trim();
        String client = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp;
        enforceLoginRateLimit(normalizedUsername, client);

        boolean usernameMatches = RequestSignature.constantTimeEquals(
                admin.getUsername().trim(), normalizedUsername);
        boolean passwordMatches = RequestSignature.constantTimeEquals(
                admin.getPassword(), password == null ? "" : password);
        if (!usernameMatches || !passwordMatches) {
            recordLoginFailure(normalizedUsername, client);
            throw new ApiException(ErrorCode.ADMIN_UNAUTHORIZED, "用户名或密码错误");
        }

        clearLoginFailures(normalizedUsername, client);
        String token = randomToken();
        long ttlSeconds = Math.max(3600L, admin.getSessionTtlHours() * 3600L);
        Instant expiresAt = clock.instant().plusSeconds(ttlSeconds);
        try {
            Crydis.set(sessionKey(token), normalizedUsername + "|" + expiresAt.getEpochSecond(),
                    ttlSeconds, TimeUnit.SECONDS);
        } catch (RuntimeException e) {
            throw ApiException.internal("管理端会话服务不可用");
        }
        return new LoginResult(token, normalizedUsername, expiresAt);
    }

    /**
     * 校验会话 token；同时兼容配置中的旧静态 admin token。
     * Redis 不可用时按未登录处理（fail-closed），但静态 token 仍可用。
     */
    public Optional<SessionInfo> validate(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        CaptchaServerProperties.Admin admin = properties.getAdmin();
        String legacyToken = admin.getToken();
        if (legacyToken != null && !legacyToken.isBlank()
                && RequestSignature.constantTimeEquals(legacyToken, token)) {
            return Optional.of(new SessionInfo("admin", null));
        }
        try {
            String value = Crydis.get(sessionKey(token));
            if (value == null || value.isBlank()) {
                return Optional.empty();
            }
            int index = value.lastIndexOf('|');
            if (index <= 0) {
                return Optional.empty();
            }
            String username = value.substring(0, index);
            long expiresEpoch = Long.parseLong(value.substring(index + 1));
            if (expiresEpoch <= clock.instant().getEpochSecond()) {
                Crydis.delete(sessionKey(token));
                return Optional.empty();
            }
            return Optional.of(new SessionInfo(username, Instant.ofEpochSecond(expiresEpoch)));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    public void logout(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        try {
            Crydis.delete(sessionKey(token));
        } catch (RuntimeException e) {
            // 退出登录失败不阻断用户，客户端仍会清除本地 token
        }
    }

    private void enforceLoginRateLimit(String username, String clientIp) {
        try {
            Long count = Crydis.incrBy(failKey(username, clientIp), 1L);
            if (count != null && count == 1L) {
                Crydis.expire(failKey(username, clientIp),
                        Math.max(60L, properties.getAdmin().getLoginLockMinutes() * 60L),
                        TimeUnit.SECONDS);
            }
            if (count != null && count > properties.getAdmin().getLoginMaxAttempts()) {
                long retryAfter = Math.max(1L, Crydis.ttl(failKey(username, clientIp)));
                throw new ApiException(ErrorCode.RATE_LIMITED,
                        "登录尝试次数过多，请 " + Math.max(1L, (retryAfter + 59) / 60) + " 分钟后再试",
                        retryAfter);
            }
        } catch (ApiException e) {
            throw e;
        } catch (RuntimeException e) {
            throw ApiException.internal("管理端登录限流服务不可用");
        }
    }

    private void recordLoginFailure(String username, String clientIp) {
        // 计数已在 enforceLoginRateLimit 中自增
    }

    private void clearLoginFailures(String username, String clientIp) {
        try {
            Crydis.delete(failKey(username, clientIp));
        } catch (RuntimeException ignored) {
            // 清理失败不影响登录
        }
    }

    private String failKey(String username, String clientIp) {
        return FAIL_KEY_PREFIX + sha256Hex(
                username.toLowerCase(Locale.ROOT) + "|" + clientIp);
    }

    private static String sessionKey(String token) {
        return SESSION_KEY_PREFIX + sha256Hex(token);
    }

    private static String randomToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HEX.formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    /**
     * 登录成功返回：token 只返回一次，客户端保存到 sessionStorage
     */
    public record LoginResult(String token, String username, Instant expiresAt) {
    }

    /**
     * 已认证会话信息；静态 token 的 expiresAt 为 null
     */
    public record SessionInfo(String username, Instant expiresAt) {
    }
}
