package cn.cikian.captcha.server.portal.domain;

import java.time.Instant;

/**
 * <p>
 * 邮箱验证码记录：只保存 HMAC 摘要、有效期与尝试次数
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public record EmailCode(long id, String email, String purpose, String codeHash,
                        Instant expiresAt, Instant consumedAt, int attempts, Instant createdAt) {
}
