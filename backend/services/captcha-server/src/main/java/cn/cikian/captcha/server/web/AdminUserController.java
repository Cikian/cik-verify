package cn.cikian.captcha.server.web;

import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.ClientIpResolver;
import cn.cikian.captcha.server.portal.domain.PageResult;
import cn.cikian.captcha.server.portal.service.AuditAction;
import cn.cikian.captcha.server.portal.service.AuditService;
import cn.cikian.captcha.server.service.AdminUserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * <p>
 * 管理面客户用户接口：分页检索、详情、启停与套餐切换
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@RestController
@RequestMapping("/admin/v1/users")
public class AdminUserController {

    private final AdminUserService adminUserService;
    private final AuditService auditService;
    private final ClientIpResolver clientIpResolver;

    public AdminUserController(AdminUserService adminUserService, AuditService auditService,
                               ClientIpResolver clientIpResolver) {
        this.adminUserService = adminUserService;
        this.auditService = auditService;
        this.clientIpResolver = clientIpResolver;
    }

    @GetMapping
    public ApiResponse<PageResult<AdminUserViews.User>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String planCode,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ofSuccess(adminUserService.list(keyword, planCode, status, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<AdminUserViews.UserDetail> detail(@PathVariable long id) {
        return ApiResponse.ofSuccess(adminUserService.detail(id));
    }

    @PostMapping("/{id}/enable")
    public ApiResponse<AdminUserViews.User> enable(@PathVariable long id,
                                                   HttpServletRequest request) {
        return toggle(id, true, request);
    }

    @PostMapping("/{id}/disable")
    public ApiResponse<AdminUserViews.User> disable(@PathVariable long id,
                                                    HttpServletRequest request) {
        return toggle(id, false, request);
    }

    @PutMapping("/{id}/plan")
    public ApiResponse<AdminUserViews.UserPlanChange> changePlan(
            @PathVariable long id, @RequestBody UserPlanRequest request,
            HttpServletRequest httpRequest) {
        AdminUserViews.UserPlanChange result = adminUserService.changePlan(
                id, request == null ? null : request.planCode());
        auditService.recordAdmin(result.user().email(),
                AuditAction.USER_PLAN_CHANGE, result.user().email(),
                "planCode -> " + result.user().planCode(), clientIp(httpRequest));
        return ApiResponse.ofSuccess(result);
    }

    private ApiResponse<AdminUserViews.User> toggle(long id, boolean enabled,
                                                    HttpServletRequest request) {
        AdminUserViews.User user = adminUserService.setEnabled(id, enabled);
        auditService.recordAdmin(user.email(), enabled ? AuditAction.USER_ENABLE : AuditAction.USER_DISABLE,
                user.email(), "status -> " + user.status(), clientIp(request));
        return ApiResponse.ofSuccess(user);
    }

    private String clientIp(HttpServletRequest request) {
        return AdminClientIp.resolve(request, clientIpResolver);
    }

    public record UserPlanRequest(String planCode) {
    }
}
