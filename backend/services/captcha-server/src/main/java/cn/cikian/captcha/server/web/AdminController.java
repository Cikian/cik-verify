package cn.cikian.captcha.server.web;

import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ClientIpResolver;
import cn.cikian.captcha.server.config.AppDefinition;
import cn.cikian.captcha.server.config.AppRegistry;
import cn.cikian.captcha.server.portal.service.AuditAction;
import cn.cikian.captcha.server.portal.service.AuditService;
import cn.cikian.captcha.server.service.AdminService;
import cn.cikian.captcha.server.service.OverviewService;
import cn.cikian.captcha.server.service.UsageService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * <p>
 * 管理面接口：独立端口 + Admin Token + IP 白名单，仅返回脱敏数据
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@RestController
@RequestMapping("/admin/v1")
public class AdminController {

    private static final Logger log = LoggerFactory.getLogger(AdminController.class);
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private final AppRegistry appRegistry;
    private final AdminService adminService;
    private final OverviewService overviewService;
    private final AuditService auditService;
    private final ClientIpResolver clientIpResolver;
    private final Clock clock;

    public AdminController(AppRegistry appRegistry, AdminService adminService,
                           OverviewService overviewService, AuditService auditService,
                           ClientIpResolver clientIpResolver, Clock clock) {
        this.appRegistry = appRegistry;
        this.adminService = adminService;
        this.overviewService = overviewService;
        this.auditService = auditService;
        this.clientIpResolver = clientIpResolver;
        this.clock = clock;
    }

    @GetMapping("/overview")
    public ApiResponse<OverviewService.Overview> overview() {
        return ApiResponse.ofSuccess(overviewService.view());
    }

    @GetMapping("/apps")
    public ApiResponse<List<AdminViews.App>> apps() {
        List<AdminViews.App> apps = appRegistry.snapshot().stream().map(AdminViews.App::from).toList();
        return ApiResponse.ofSuccess(apps);
    }

    @GetMapping("/apps/{appId}")
    public ApiResponse<AdminViews.App> app(@PathVariable String appId) {
        return ApiResponse.ofSuccess(AdminViews.App.from(adminService.get(appId)));
    }

    @PostMapping("/apps")
    public ApiResponse<AdminViews.CreatedApp> createApp(@RequestBody AdminAppRequest request,
                                                        HttpServletRequest httpRequest) {
        AdminService.CreatedApp created = adminService.create(toInput(request));
        log.info("admin_action action=create-app appId={} clientIp={}",
                created.app().getAppId(), clientIp(httpRequest));
        auditService.recordAdmin(null, AuditAction.ADMIN_APP_CREATE, created.app().getAppId(),
                "name=" + created.app().getAppName(), clientIp(httpRequest));
        return ApiResponse.ofSuccess(new AdminViews.CreatedApp(
                AdminViews.App.from(created.app()), created.secret()));
    }

    @PutMapping("/apps/{appId}")
    public ApiResponse<AdminViews.App> updateApp(@PathVariable String appId,
                                                 @RequestBody AdminAppRequest request,
                                                 HttpServletRequest httpRequest) {
        AppDefinition app = adminService.update(appId, toInput(request));
        log.info("admin_action action=update-app appId={} clientIp={}", appId, clientIp(httpRequest));
        auditService.recordAdmin(null, AuditAction.ADMIN_APP_UPDATE, appId,
                "name=" + app.getAppName(), clientIp(httpRequest));
        return ApiResponse.ofSuccess(AdminViews.App.from(app));
    }

    @DeleteMapping("/apps/{appId}")
    public ApiResponse<Boolean> deleteApp(@PathVariable String appId,
                                          HttpServletRequest request) {
        adminService.delete(appId);
        log.info("admin_action action=delete-app appId={} clientIp={}", appId, clientIp(request));
        auditService.recordAdmin(null, AuditAction.ADMIN_APP_DELETE, appId, null, clientIp(request));
        return ApiResponse.ofSuccess(true);
    }

    @PostMapping("/apps/{appId}/enable")
    public ApiResponse<AdminViews.Toggle> enable(@PathVariable String appId, HttpServletRequest request) {
        return toggle(appId, true, request);
    }

    @PostMapping("/apps/{appId}/disable")
    public ApiResponse<AdminViews.Toggle> disable(@PathVariable String appId, HttpServletRequest request) {
        return toggle(appId, false, request);
    }

    @PostMapping("/apps/{appId}/rotate-secret")
    public ApiResponse<AdminViews.RotateSecret> rotateSecret(@PathVariable String appId,
                                                             HttpServletRequest request) {
        AdminService.RotateSecretResult result = adminService.rotateSecret(appId);
        log.info("admin_action action=rotate-secret appId={} clientIp={}", appId, clientIp(request));
        auditService.recordAdmin(null, AuditAction.ADMIN_APP_SECRET_ROTATE, appId, null,
                clientIp(request));
        return ApiResponse.ofSuccess(new AdminViews.RotateSecret(result.appId(), result.secret(),
                "current", format(result.createdAt()), format(result.previousSecretExpiresAt())));
    }

    @GetMapping("/apps/{appId}/usage")
    public ApiResponse<AdminViews.Usage> usage(@PathVariable String appId,
                                               @RequestParam String from,
                                               @RequestParam String to) {
        LocalDate start;
        LocalDate end;
        try {
            start = LocalDate.parse(from);
            end = LocalDate.parse(to);
        } catch (DateTimeParseException e) {
            throw ApiException.invalidParam("日期格式必须为 yyyy-MM-dd");
        }
        List<AdminViews.UsageItem> items;
        try {
            items = adminService.usage(appId, start, end).stream()
                    .map(item -> new AdminViews.UsageItem(item.date().toString(),
                            item.challenge(), item.verify()))
                    .toList();
        } catch (IllegalArgumentException e) {
            throw ApiException.invalidParam(e.getMessage());
        }
        return ApiResponse.ofSuccess(new AdminViews.Usage(appId, items));
    }

    @PostMapping("/reload")
    public ApiResponse<AdminViews.Reload> reload(HttpServletRequest request) {
        int count = appRegistry.reload();
        log.info("admin_action action=reload appCount={} clientIp={}", count, clientIp(request));
        return ApiResponse.ofSuccess(new AdminViews.Reload(count, format(clock.instant())));
    }

    private ApiResponse<AdminViews.Toggle> toggle(String appId, boolean enabled,
                                                  HttpServletRequest request) {
        boolean persisted = appRegistry.setEnabled(appId, enabled);
        log.info("admin_action action={} appId={} persisted={} clientIp={}",
                enabled ? "enable" : "disable", appId, persisted, clientIp(request));
        auditService.recordAdmin(null, enabled ? AuditAction.ADMIN_APP_ENABLE : AuditAction.ADMIN_APP_DISABLE,
                appId, "enabled=" + enabled, clientIp(request));
        return ApiResponse.ofSuccess(new AdminViews.Toggle(appId, enabled, persisted));
    }

    private String clientIp(HttpServletRequest request) {
        return AdminClientIp.resolve(request, clientIpResolver);
    }

    private AdminService.AppInput toInput(AdminAppRequest request) {
        AdminAppRequest.Quotas quotas = request.quotas();
        AdminService.QuotaInput quotaInput = quotas == null ? null
                : new AdminService.QuotaInput(quotas.challengePerMinute(),
                quotas.verifyPerMinute(), quotas.challengePerDay());
        return new AdminService.AppInput(request.appId(), request.enabled(), request.allowedTypes(),
                request.defaultType(), quotaInput, request.allowedIps(), request.ticketTtlSeconds());
    }

    private String format(Instant instant) {
        return instant == null ? null : TIME_FORMAT.format(instant.atZone(clock.getZone()));
    }
}
