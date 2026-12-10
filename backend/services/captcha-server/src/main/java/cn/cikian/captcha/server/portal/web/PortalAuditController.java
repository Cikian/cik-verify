package cn.cikian.captcha.server.portal.web;

import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.portal.common.PortalRequestContext;
import cn.cikian.captcha.server.portal.common.PortalTime;
import cn.cikian.captcha.server.portal.domain.AuditEntry;
import cn.cikian.captcha.server.portal.domain.PortalUser;
import cn.cikian.captcha.server.portal.domain.PortalViews;
import cn.cikian.captcha.server.portal.service.AuditAction;
import cn.cikian.captcha.server.portal.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

/**
 * <p>
 * 门户审计接口：GET /portal/v1/audit?limit=20（当前用户最近操作，最多 50 条）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@RestController
public class PortalAuditController {

    private final AuditService auditService;
    private final Clock clock;

    public PortalAuditController(AuditService auditService, Clock clock) {
        this.auditService = auditService;
        this.clock = clock;
    }

    @GetMapping("/portal/v1/audit")
    public ApiResponse<List<PortalViews.Audit>> audit(
            @RequestParam(defaultValue = "20") int limit, HttpServletRequest request) {
        PortalUser user = PortalRequestContext.user(request);
        if (user == null) {
            throw new ApiException(ErrorCode.PORTAL_UNAUTHORIZED,
                    ErrorCode.PORTAL_UNAUTHORIZED.getDefaultMessage());
        }
        List<PortalViews.Audit> result = new ArrayList<>();
        for (AuditEntry entry : auditService.listForUser(user.id(), limit)) {
            result.add(new PortalViews.Audit(entry.action(), AuditAction.labelOf(entry.action()),
                    entry.target(), entry.ip(),
                    PortalTime.iso(entry.createdAt(), clock.getZone())));
        }
        return ApiResponse.ofSuccess(result);
    }
}
