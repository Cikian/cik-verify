package cn.cikian.captcha.server.web;

import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.ClientIpResolver;
import cn.cikian.captcha.server.portal.domain.Plan;
import cn.cikian.captcha.server.portal.service.AuditAction;
import cn.cikian.captcha.server.portal.service.AuditService;
import cn.cikian.captcha.server.portal.service.PlanService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Locale;

/**
 * <p>
 * 管理面套餐接口：列表、创建、更新（可同步门户应用）、删除与启停
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@RestController
@RequestMapping("/admin/v1/plans")
public class AdminPlanController {

    private final PlanService planService;
    private final AuditService auditService;
    private final ClientIpResolver clientIpResolver;

    public AdminPlanController(PlanService planService, AuditService auditService,
                               ClientIpResolver clientIpResolver) {
        this.planService = planService;
        this.auditService = auditService;
        this.clientIpResolver = clientIpResolver;
    }

    @GetMapping
    public ApiResponse<List<AdminPlanViews.Plan>> list() {
        List<AdminPlanViews.Plan> plans = planService.listAll().stream().map(this::toView).toList();
        return ApiResponse.ofSuccess(plans);
    }

    @PostMapping
    public ApiResponse<AdminPlanViews.Plan> create(@RequestBody AdminPlanRequest request,
                                                   HttpServletRequest httpRequest) {
        Plan plan = planService.create(toInput(request));
        auditService.recordAdmin(null, AuditAction.PLAN_CREATE, plan.code(),
                "name=" + plan.name(), clientIp(httpRequest));
        return ApiResponse.ofSuccess(toView(plan));
    }

    @PutMapping("/{code}")
    public ApiResponse<AdminPlanViews.PlanUpdate> update(@PathVariable String code,
                                                         @RequestBody AdminPlanRequest request,
                                                         HttpServletRequest httpRequest) {
        boolean syncApps = request == null || request.syncApps() == null || request.syncApps();
        PlanService.PlanUpdateResult result = planService.update(normalize(code),
                toInput(request), syncApps);
        auditService.recordAdmin(null, AuditAction.PLAN_UPDATE, result.plan().code(),
                "syncApps=" + syncApps + " synced=" + result.syncedApps(), clientIp(httpRequest));
        return ApiResponse.ofSuccess(new AdminPlanViews.PlanUpdate(
                toView(result.plan()), result.syncedApps()));
    }

    @DeleteMapping("/{code}")
    public ApiResponse<Boolean> delete(@PathVariable String code, HttpServletRequest request) {
        String planCode = normalize(code);
        planService.delete(planCode);
        auditService.recordAdmin(null, AuditAction.PLAN_DELETE, planCode, null, clientIp(request));
        return ApiResponse.ofSuccess(true);
    }

    @PostMapping("/{code}/enable")
    public ApiResponse<AdminPlanViews.Plan> enable(@PathVariable String code,
                                                   HttpServletRequest request) {
        return toggle(code, true, request);
    }

    @PostMapping("/{code}/disable")
    public ApiResponse<AdminPlanViews.Plan> disable(@PathVariable String code,
                                                    HttpServletRequest request) {
        return toggle(code, false, request);
    }

    private ApiResponse<AdminPlanViews.Plan> toggle(String code, boolean enabled,
                                                    HttpServletRequest request) {
        Plan plan = planService.setEnabled(normalize(code), enabled);
        auditService.recordAdmin(null, enabled ? AuditAction.PLAN_ENABLE : AuditAction.PLAN_DISABLE,
                plan.code(), null, clientIp(request));
        return ApiResponse.ofSuccess(toView(plan));
    }

    private AdminPlanViews.Plan toView(Plan plan) {
        return new AdminPlanViews.Plan(plan.code(), plan.name(), plan.description(), plan.maxApps(),
                plan.allowedTypes().stream().sorted().toList(),
                new AdminPlanViews.Quota(plan.quotas().getChallengePerMinute(),
                        plan.quotas().getVerifyPerMinute(),
                        plan.quotas().getChallengePerDay()),
                plan.ticketTtlSeconds(), plan.enabled(), plan.sortOrder(),
                planService.userCount(plan.code()), planService.appCount(plan.code()),
                plan.builtin());
    }

    private PlanService.PlanInput toInput(AdminPlanRequest request) {
        if (request == null) {
            return new PlanService.PlanInput(null, null, null, null, null, null, null, null, null);
        }
        return new PlanService.PlanInput(request.code(), request.name(), request.description(),
                request.maxApps(), request.allowedTypes(), request.quotas(),
                request.ticketTtlSeconds(), request.enabled(), request.sortOrder());
    }

    private String normalize(String code) {
        return code == null ? null : code.trim().toUpperCase(Locale.ROOT);
    }

    private String clientIp(HttpServletRequest request) {
        return AdminClientIp.resolve(request, clientIpResolver);
    }

    public record AdminPlanRequest(String code, String name, String description, Integer maxApps,
                                   List<String> allowedTypes, PlanService.QuotaInput quotas,
                                   Integer ticketTtlSeconds, Boolean enabled, Integer sortOrder,
                                   Boolean syncApps) {
    }
}
