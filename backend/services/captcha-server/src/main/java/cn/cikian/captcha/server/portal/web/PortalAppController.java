package cn.cikian.captcha.server.portal.web;

import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.portal.common.PortalRequestContext;
import cn.cikian.captcha.server.portal.domain.PortalUser;
import cn.cikian.captcha.server.portal.domain.PortalViews;
import cn.cikian.captcha.server.portal.service.PortalAppService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * <p>
 * 门户应用自助管理：/portal/v1/apps/**（严格按归属用户隔离，secret 只在创建/轮换返回一次）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@RestController
@RequestMapping("/portal/v1/apps")
public class PortalAppController {

    private final PortalAppService appService;

    public PortalAppController(PortalAppService appService) {
        this.appService = appService;
    }

    @GetMapping
    public ApiResponse<List<PortalViews.App>> list(HttpServletRequest request) {
        return ApiResponse.ofSuccess(appService.list(requireUser(request)));
    }

    @PostMapping
    public ApiResponse<PortalViews.CreatedApp> create(@RequestBody PortalRequests.CreateApp body,
                                                      HttpServletRequest request) {
        if (body == null) {
            throw ApiException.invalidParam("请求体不能为空");
        }
        return ApiResponse.ofSuccess(appService.create(requireUser(request), body.name(),
                PortalRequestContext.clientIp(request)));
    }

    @GetMapping("/{appId}")
    public ApiResponse<PortalViews.App> detail(@PathVariable String appId,
                                               HttpServletRequest request) {
        return ApiResponse.ofSuccess(appService.get(requireUser(request), appId));
    }

    @PutMapping("/{appId}")
    public ApiResponse<PortalViews.App> rename(@PathVariable String appId,
                                               @RequestBody PortalRequests.UpdateApp body,
                                               HttpServletRequest request) {
        if (body == null) {
            throw ApiException.invalidParam("请求体不能为空");
        }
        return ApiResponse.ofSuccess(appService.rename(requireUser(request), appId, body.name(),
                PortalRequestContext.clientIp(request)));
    }

    @PostMapping("/{appId}/enable")
    public ApiResponse<PortalViews.App> enable(@PathVariable String appId,
                                               HttpServletRequest request) {
        return toggle(appId, true, request);
    }

    @PostMapping("/{appId}/disable")
    public ApiResponse<PortalViews.App> disable(@PathVariable String appId,
                                                HttpServletRequest request) {
        return toggle(appId, false, request);
    }

    @PostMapping("/{appId}/rotate-secret")
    public ApiResponse<PortalViews.RotatedSecret> rotateSecret(@PathVariable String appId,
                                                               HttpServletRequest request) {
        return ApiResponse.ofSuccess(appService.rotateSecret(requireUser(request), appId,
                PortalRequestContext.clientIp(request)));
    }

    @DeleteMapping("/{appId}")
    public ApiResponse<Boolean> delete(@PathVariable String appId, HttpServletRequest request) {
        appService.delete(requireUser(request), appId, PortalRequestContext.clientIp(request));
        return ApiResponse.ofSuccess(true);
    }

    @GetMapping("/{appId}/usage")
    public ApiResponse<PortalViews.AppUsage> usage(@PathVariable String appId,
                                                   @RequestParam String from,
                                                   @RequestParam String to,
                                                   HttpServletRequest request) {
        LocalDate start;
        LocalDate end;
        try {
            start = LocalDate.parse(from);
            end = LocalDate.parse(to);
        } catch (DateTimeParseException e) {
            throw ApiException.invalidParam("日期格式必须为 yyyy-MM-dd");
        }
        return ApiResponse.ofSuccess(appService.usage(requireUser(request), appId, start, end));
    }

    private ApiResponse<PortalViews.App> toggle(String appId, boolean enabled,
                                                HttpServletRequest request) {
        return ApiResponse.ofSuccess(appService.setEnabled(requireUser(request), appId, enabled,
                PortalRequestContext.clientIp(request)));
    }

    private PortalUser requireUser(HttpServletRequest request) {
        PortalUser user = PortalRequestContext.user(request);
        if (user == null) {
            throw new ApiException(ErrorCode.PORTAL_UNAUTHORIZED,
                    ErrorCode.PORTAL_UNAUTHORIZED.getDefaultMessage());
        }
        return user;
    }
}
