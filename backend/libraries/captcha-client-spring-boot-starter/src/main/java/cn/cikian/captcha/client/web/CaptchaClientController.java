package cn.cikian.captcha.client.web;

import cn.cikian.captcha.client.ApiResult;
import cn.cikian.captcha.client.CaptchaClient;
import cn.cikian.captcha.client.ticket.CaptchaTicketService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * <p>
 * 下游项目自动注册的两个接口：代理 challenge/verify，并在 verify 成功后签发 ticket
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@RestController
public class CaptchaClientController {

    private static final Logger log = LoggerFactory.getLogger(CaptchaClientController.class);

    private final CaptchaClient captchaClient;
    private final CaptchaTicketService ticketService;

    public CaptchaClientController(CaptchaClient captchaClient, CaptchaTicketService ticketService) {
        this.captchaClient = captchaClient;
        this.ticketService = ticketService;
    }

    @PostMapping("${ck.captcha.endpoints.challenge-path:/api/captcha/challenge}")
    public ApiResult<Object> challenge(@RequestBody(required = false) ChallengeRequest body,
                                       HttpServletRequest request) {
        try {
            String clientIp = ticketService.resolveClientIp(request);
            return captchaClient.challenge(body == null ? null : body.type(), clientIp);
        } catch (RuntimeException e) {
            log.error("captcha_client_challenge_error type={} error={}", e.getClass().getSimpleName(),
                    e.getMessage());
            return ApiResult.error(5000, "验证码服务暂不可用");
        }
    }

    @PostMapping("${ck.captcha.endpoints.verify-path:/api/captcha/verify}")
    public ApiResult<Object> verify(@RequestBody(required = false) VerifyRequest body,
                                    HttpServletRequest request) {
        if (body == null || body.id() == null || body.id().isBlank()) {
            return ApiResult.error(403, "请求参数非法");
        }
        try {
            ApiResult<Object> result = captchaClient.verify(body.id(), body.data());
            if (!result.isSuccess()) {
                return result;
            }
            String ticket = ticketService.issue(request);
            return ApiResult.success(Map.of("ticket", ticket));
        } catch (RuntimeException e) {
            log.error("captcha_client_verify_error error={}", e.getClass().getSimpleName());
            return ApiResult.error(5000, "验证码服务暂不可用");
        }
    }
}
