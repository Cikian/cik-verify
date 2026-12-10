package cn.cikian.captcha.server.portal.domain;

import java.time.Instant;

/**
 * <p>
 * 操作审计记录
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public record AuditEntry(long id, Long userId, String email, String actor, String action,
                         String target, String detail, String ip, Instant createdAt) {
}
