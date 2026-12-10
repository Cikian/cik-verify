package cn.cikian.captcha.server.portal.service;

import cn.cikian.captcha.server.portal.domain.AuditEntry;
import cn.cikian.captcha.server.portal.domain.PageResult;
import cn.cikian.captcha.server.portal.repository.AuditRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * <p>
 * 操作审计：业务动作只记录必要信息，审计写入失败不影响主流程
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    /** 门户用户动作最多保留的展示条数 */
    public static final int USER_AUDIT_MAX = 50;

    private final AuditRepository auditRepository;

    public AuditService(AuditRepository auditRepository) {
        this.auditRepository = auditRepository;
    }

    public void recordUser(long userId, String email, AuditAction action, String target,
                           String detail, String ip) {
        insert(userId, email, "USER", action, target, detail, ip);
    }

    public void recordAnonymous(String email, AuditAction action, String target,
                                String detail, String ip) {
        insert(null, email, "SYSTEM", action, target, detail, ip);
    }

    public void recordAdmin(String email, AuditAction action, String target,
                            String detail, String ip) {
        insert(null, email, "ADMIN", action, target, detail, ip);
    }

    public List<AuditEntry> listForUser(long userId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, USER_AUDIT_MAX));
        return auditRepository.findByUser(userId, safeLimit);
    }

    public PageResult<AuditEntry> search(String action, String keyword, Instant from, Instant to,
                                         int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        long total = auditRepository.countSearch(action, keyword, from, to);
        List<AuditEntry> items = total == 0 ? List.of()
                : auditRepository.search(action, keyword, from, to,
                (safePage - 1) * safeSize, safeSize);
        return new PageResult<>(items, safePage, safeSize, total);
    }

    private void insert(Long userId, String email, String actor, AuditAction action,
                        String target, String detail, String ip) {
        try {
            auditRepository.insert(userId, email, actor, action.name(), target, detail, ip);
        } catch (RuntimeException e) {
            log.warn("审计写入失败 action={} userId={} error={}", action, userId, e.toString());
        }
    }
}
