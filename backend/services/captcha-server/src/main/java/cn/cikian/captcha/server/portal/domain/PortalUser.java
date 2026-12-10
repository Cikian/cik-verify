package cn.cikian.captcha.server.portal.domain;

import java.time.Instant;

/**
 * <p>
 * 门户客户账号；不包含明文密码，只保存 PBKDF2 摘要
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public record PortalUser(long id, String email, String passwordHash, String nickname,
                         String planCode, String status, Instant emailVerifiedAt,
                         Instant lastLoginAt, String lastLoginIp, int failedLoginCount,
                         Instant lockedUntil, Instant createdAt, Instant updatedAt) {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_DISABLED = "DISABLED";

    public boolean isActive() {
        return STATUS_ACTIVE.equalsIgnoreCase(status);
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public String displayName() {
        return nickname == null || nickname.isBlank() ? email : nickname;
    }
}
