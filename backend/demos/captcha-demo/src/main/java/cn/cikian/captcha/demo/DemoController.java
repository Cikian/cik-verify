package cn.cikian.captcha.demo;

import cn.cikian.captcha.client.ticket.CaptchaTicketService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * <p>
 * 演示用业务接口：验证通过后接收前端提交的一次性 ticket 并消费，模拟发送短信验证码
 * </p>
 *
 * <p>
 * 真实业务中，凡是需要“先完成人机校验”的动作（发送短信、登录、注册、领券等），
 * 都应先调用 {@link CaptchaTicketService#consume(String, HttpServletRequest)}，
 * 消费成功后才执行业务逻辑；ticket 是一次性的，重复提交必然失败。
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@RestController
@RequestMapping("/api/demo")
public class DemoController {

    private static final Logger log = LoggerFactory.getLogger(DemoController.class);

    private static final int CODE_SUCCESS = 200;
    private static final int CODE_TICKET_INVALID = 4000;
    private static final String MSG_TICKET_INVALID = "ticket 无效或已使用";

    private final CaptchaTicketService ticketService;

    public DemoController(CaptchaTicketService ticketService) {
        this.ticketService = ticketService;
    }

    /**
     * 消费 ticket 并“发送验证码”。
     *
     * @param body    请求体，仅包含验证成功后拿到的 ticket
     * @param request 用于校验 ticket 绑定的客户端 IP / UA
     * @return 成功 {@code {code:200, msg:"验证通过，验证码已发送（演示）"}}；
     * 失败（空值、格式非法、已使用、过期、IP/UA 不匹配、存储不可用）统一返回 4000
     */
    @PostMapping("/send-code")
    public DemoResult sendCode(@RequestBody(required = false) SendCodeRequest body,
                               HttpServletRequest request) {
        if (body == null || body.ticket() == null || body.ticket().isBlank()) {
            log.info("demo_send_code_rejected reason=missing_ticket");
            return DemoResult.error(CODE_TICKET_INVALID, MSG_TICKET_INVALID);
        }
        // 一次性消费：失败一律 fail-closed，绝不因为 ticket 问题放行业务动作
        if (!ticketService.consume(body.ticket().trim(), request)) {
            log.info("demo_send_code_rejected reason=ticket_invalid_or_used");
            return DemoResult.error(CODE_TICKET_INVALID, MSG_TICKET_INVALID);
        }
        log.info("demo_send_code_success");
        return new DemoResult(CODE_SUCCESS, "验证通过，验证码已发送（演示）");
    }

    /**
     * 发送验证码请求体。
     *
     * @param ticket 验证成功后由 SDK 签发的一次性票据
     */
    public record SendCodeRequest(String ticket) {
    }

    /**
     * 演示接口统一响应。
     *
     * @param code 200 成功；4000 ticket 无效或已使用
     * @param msg  提示文案
     */
    public record DemoResult(int code, String msg) {

        public static DemoResult error(int code, String msg) {
            return new DemoResult(code, msg);
        }
    }
}
