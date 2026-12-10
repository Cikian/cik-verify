package cn.cikian.captcha.server.portal.web;

import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.portal.common.PortalRequestContext;
import cn.cikian.captcha.server.portal.domain.PortalUser;
import cn.cikian.captcha.server.portal.domain.PortalViews;
import cn.cikian.captcha.server.portal.domain.SessionRecord;
import cn.cikian.captcha.server.portal.service.PortalAuthService;
import cn.cikian.captcha.server.portal.service.PortalEmailCodeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * <p>
 * 门户认证接口：/portal/v1/auth/**（公开接口无需登录，其余由 PortalAuthFilter 鉴权）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@RestController
@RequestMapping("/portal/v1/auth")
public class PortalAuthController {

    private final PortalAuthService authService;
    private final PortalEmailCodeService emailCodeService;

    public PortalAuthController(PortalAuthService authService,
                                PortalEmailCodeService emailCodeService) {
        this.authService = authService;
        this.emailCodeService = emailCodeService;
    }

    @PostMapping("/email-code")
    public ApiResponse<PortalViews.EmailCodeResult> emailCode(
            @RequestBody PortalRequests.EmailCode body, HttpServletRequest request) {
        requireBody(body);
        PortalEmailCodeService.SendResult result = emailCodeService.send(body.email(),
                body.purpose(), body.captchaTicket(), request);
        return ApiResponse.ofSuccess(new PortalViews.EmailCodeResult(result.expiresInSeconds(),
                result.resendAfterSeconds()));
    }

    @PostMapping("/register")
    public ApiResponse<PortalViews.AuthResult> register(@RequestBody PortalRequests.Register body,
                                                        HttpServletRequest request,
                                                        HttpServletResponse response) {
        requireBody(body);
        return ApiResponse.ofSuccess(authService.register(body.email(), body.code(),
                body.password(), body.nickname(), request, response));
    }

    @PostMapping("/login")
    public ApiResponse<PortalViews.AuthResult> login(@RequestBody PortalRequests.Login body,
                                                     HttpServletRequest request,
                                                     HttpServletResponse response) {
        requireBody(body);
        return ApiResponse.ofSuccess(authService.login(body.email(), body.password(),
                body.captchaTicket(), request, response));
    }

    @PostMapping("/password/reset")
    public ApiResponse<Boolean> resetPassword(@RequestBody PortalRequests.ResetPassword body,
                                              HttpServletRequest request) {
        requireBody(body);
        authService.resetPassword(body.email(), body.code(), body.password(), request);
        return ApiResponse.ofSuccess(true);
    }

    @GetMapping("/me")
    public ApiResponse<PortalViews.Me> me(HttpServletRequest request) {
        return ApiResponse.ofSuccess(authService.me(requireUser(request), requireSession(request)));
    }

    @PostMapping("/logout")
    public ApiResponse<Boolean> logout(HttpServletRequest request, HttpServletResponse response) {
        authService.logout(PortalRequestContext.user(request),
                PortalRequestContext.tokenHash(request), request, response);
        return ApiResponse.ofSuccess(true);
    }

    @PostMapping("/logout-all")
    public ApiResponse<Boolean> logoutAll(HttpServletRequest request, HttpServletResponse response) {
        authService.logoutAll(requireUser(request), PortalRequestContext.tokenHash(request),
                request, response);
        return ApiResponse.ofSuccess(true);
    }

    @PostMapping("/password")
    public ApiResponse<Boolean> changePassword(@RequestBody PortalRequests.ChangePassword body,
                                               HttpServletRequest request) {
        requireBody(body);
        authService.changePassword(requireUser(request), PortalRequestContext.tokenHash(request),
                body.currentPassword(), body.newPassword(), request);
        return ApiResponse.ofSuccess(true);
    }

    private PortalUser requireUser(HttpServletRequest request) {
        PortalUser user = PortalRequestContext.user(request);
        if (user == null) {
            throw new ApiException(ErrorCode.PORTAL_UNAUTHORIZED,
                    ErrorCode.PORTAL_UNAUTHORIZED.getDefaultMessage());
        }
        return user;
    }

    private SessionRecord requireSession(HttpServletRequest request) {
        SessionRecord session = PortalRequestContext.session(request);
        if (session == null) {
            throw new ApiException(ErrorCode.PORTAL_UNAUTHORIZED,
                    ErrorCode.PORTAL_UNAUTHORIZED.getDefaultMessage());
        }
        return session;
    }

    private void requireBody(Object body) {
        if (body == null) {
            throw ApiException.invalidParam("请求体不能为空");
        }
    }
}
