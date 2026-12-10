package cn.cikian.captcha.server.portal.domain;

import java.time.Instant;

/**
 * <p>
 * 门户会话记录；token 明文只存在于浏览器 Cookie，服务端只保存 SHA-256 摘要
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public record SessionRecord(String tokenHash, long userId, String ip, String userAgent,
                            Instant createdAt, Instant lastSeenAt, Instant expiresAt) {
}
