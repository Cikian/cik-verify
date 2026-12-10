package cn.cikian.captcha.server.web;

import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.RequestContext;
import cn.cikian.captcha.server.security.AdminSessionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;

/**
 * <p>
 * 管理端登录：用户名密码（environment）换取随机会话 token；支持退出与当前会话查询。
 * 会话 token 由管理端 UI 存放在 sessionStorage，通过 X-Admin-Session 发送。
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/20
 */
@RestController
@RequestMapping("/admin/v1/auth")
public class AdminAuthController {

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private final AdminSessionService sessionService;
    private final Clock clock;

    public AdminAuthController(AdminSessionService sessionService, Clock clock) {
        this.sessionService = sessionService;
        this.clock = clock;
    }

    @PostMapping("/login")
    public ApiResponse<LoginView> login(@RequestBody(required = false) LoginRequest request,
                                        HttpServletRequest httpRequest) {
        if (request == null) {
            throw ApiException.invalidParam("请输入用户名和密码");
        }
        String username = request.username() == null ? "" : request.username().trim();
        String password = request.password() == null ? "" : request.password();
        if (username.isEmpty() || password.isEmpty()) {
            throw ApiException.invalidParam("请输入用户名和密码");
        }
        if (username.length() > 64 || password.length() > 128) {
            throw ApiException.invalidParam("用户名或密码过长");
        }
        String clientIp = (String) httpRequest.getAttribute(RequestContext.CLIENT_IP);
        AdminSessionService.LoginResult result = sessionService.login(username, password, clientIp);
        long ttlSeconds = Math.max(1L,
                result.expiresAt().getEpochSecond() - clock.instant().getEpochSecond());
        return ApiResponse.ofSuccess(new LoginView(result.token(), result.username(),
                format(result.expiresAt()), ttlSeconds));
    }

    @PostMapping("/logout")
    public ApiResponse<Boolean> logout(HttpServletRequest request) {
        Object token = request.getAttribute(RequestContext.ADMIN_TOKEN);
        sessionService.logout(token == null ? null : String.valueOf(token));
        return ApiResponse.ofSuccess(true);
    }

    @GetMapping("/me")
    public ApiResponse<MeView> me(HttpServletRequest request) {
        Object username = request.getAttribute(RequestContext.ADMIN_USERNAME);
        Object expiresAt = request.getAttribute(RequestContext.ADMIN_SESSION_EXPIRES_AT);
        return ApiResponse.ofSuccess(new MeView(
                username == null ? "admin" : String.valueOf(username),
                expiresAt instanceof Instant instant ? format(instant) : null));
    }

    private String format(Instant instant) {
        return instant == null ? null : TIME_FORMAT.format(instant.atZone(clock.getZone()));
    }

    public record LoginRequest(String username, String password) {
    }

    public record LoginView(String token, String username, String expiresAt, long sessionTtlSeconds) {
    }

    public record MeView(String username, String expiresAt) {
    }
}
