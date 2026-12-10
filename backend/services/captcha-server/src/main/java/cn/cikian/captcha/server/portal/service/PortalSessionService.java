package cn.cikian.captcha.server.portal.service;

import cn.cikian.captcha.server.portal.config.PortalProperties;
import cn.cikian.captcha.server.portal.domain.PortalUser;
import cn.cikian.captcha.server.portal.domain.SessionRecord;
import cn.cikian.captcha.server.portal.repository.SessionRepository;
import cn.cikian.captcha.server.portal.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * <p>
 * 门户会话：32 字节随机 token（只存在于 Cookie）+ SHA-256 摘要入库，
 * Cookie 使用 ResponseCookie 设置 HttpOnly/SameSite=Lax/Secure/Path/Max-Age
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Service
public class PortalSessionService {

    private static final Logger log = LoggerFactory.getLogger(PortalSessionService.class);

    private static final int TOKEN_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();

    private final PortalProperties properties;
    private final SessionRepository sessionRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public PortalSessionService(PortalProperties properties, SessionRepository sessionRepository,
                                UserRepository userRepository, Clock clock) {
        this.properties = properties;
        this.sessionRepository = sessionRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    /**
     * 新建会话并返回明文 token（仅用于写入 Cookie，不落库）
     */
    public IssuedSession issue(long userId, String ip, String userAgent) {
        String token = randomToken();
        Instant expiresAt = clock.instant().plus(Duration.ofHours(Math.max(1, properties.getSessionTtlHours())));
        sessionRepository.create(tokenHash(token), userId, ip, userAgent, expiresAt);
        return new IssuedSession(token, expiresAt);
    }

    public void writeSessionCookie(HttpServletResponse response, String token) {
        ResponseCookie cookie = baseCookie(token)
                .maxAge(Duration.ofHours(Math.max(1, properties.getSessionTtlHours())))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public void clearSessionCookie(HttpServletResponse response) {
        ResponseCookie cookie = baseCookie("").maxAge(Duration.ZERO).build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /**
     * 解析当前请求的会话；会话过期、用户不存在时返回空
     */
    public Optional<SessionContext> resolve(HttpServletRequest request) {
        String token = readToken(request);
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String hash = tokenHash(token);
        Optional<SessionRecord> session = sessionRepository.find(hash, clock.instant());
        if (session.isEmpty()) {
            return Optional.empty();
        }
        Optional<PortalUser> user = userRepository.findById(session.get().userId());
        if (user.isEmpty()) {
            sessionRepository.delete(hash);
            return Optional.empty();
        }
        return Optional.of(new SessionContext(session.get(), user.get(), hash));
    }

    /**
     * 校验 token 是否有效（不加载用户）
     */
    public Optional<SessionRecord> findSession(HttpServletRequest request) {
        String token = readToken(request);
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return sessionRepository.find(tokenHash(token), clock.instant());
    }

    public String readToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        String name = properties.getCookieName();
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    public void revoke(String tokenHash) {
        if (tokenHash != null && !tokenHash.isBlank()) {
            sessionRepository.delete(tokenHash);
        }
    }

    public void revokeAll(long userId) {
        sessionRepository.deleteByUser(userId);
    }

    public void revokeOthers(long userId, String keepTokenHash) {
        sessionRepository.deleteByUserExcept(userId, keepTokenHash);
    }

    /**
     * 低频清理过期会话（发送验证码等操作时顺带执行，避免额外定时任务）
     */
    public void cleanupExpired() {
        try {
            sessionRepository.deleteExpired(clock.instant());
        } catch (RuntimeException e) {
            log.warn("portal_session_cleanup_failed error={}", e.getClass().getSimpleName());
        }
    }

    private ResponseCookie.ResponseCookieBuilder baseCookie(String value) {
        return ResponseCookie.from(properties.getCookieName(), value)
                .httpOnly(true)
                .secure(properties.isCookieSecure())
                .sameSite("Lax")
                .path("/");
    }

    private static String randomToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String tokenHash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HEX.formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    public record IssuedSession(String token, Instant expiresAt) {
    }

    public record SessionContext(SessionRecord session, PortalUser user, String tokenHash) {
    }
}
