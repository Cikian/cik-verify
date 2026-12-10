package cn.cikian.captcha.showcase;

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
 * 展示 Demo 的业务接口：消费一次性 ticket，模拟发送验证码
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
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

    @PostMapping("/send-code")
    public DemoResult sendCode(@RequestBody(required = false) SendCodeRequest body,
                               HttpServletRequest request) {
        if (body == null || body.ticket() == null || body.ticket().isBlank()) {
            log.info("showcase_send_code_rejected reason=missing_ticket");
            return DemoResult.error(CODE_TICKET_INVALID, MSG_TICKET_INVALID);
        }
        if (!ticketService.consume(body.ticket().trim(), request)) {
            log.info("showcase_send_code_rejected reason=ticket_invalid_or_used");
            return DemoResult.error(CODE_TICKET_INVALID, MSG_TICKET_INVALID);
        }
        log.info("showcase_send_code_success");
        return new DemoResult(CODE_SUCCESS, "验证通过，验证码已发送（演示）");
    }

    public record SendCodeRequest(String ticket) {
    }

    public record DemoResult(int code, String msg) {

        public static DemoResult error(int code, String msg) {
            return new DemoResult(code, msg);
        }
    }
}
