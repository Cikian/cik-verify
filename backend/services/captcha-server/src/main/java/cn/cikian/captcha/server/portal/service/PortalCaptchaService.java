package cn.cikian.captcha.server.portal.service;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.client.ticket.CaptchaTicketService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 线上人机验证 ticket 消费：ticket 缺失/无效/已使用/存储不可用统一返回 CAPTCHA_INVALID，不向浏览器泄露内部异常
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@Service
public class PortalCaptchaService {

    private static final Logger log = LoggerFactory.getLogger(PortalCaptchaService.class);

    private final ObjectProvider<CaptchaTicketService> ticketServiceProvider;

    public PortalCaptchaService(ObjectProvider<CaptchaTicketService> ticketServiceProvider) {
        this.ticketServiceProvider = ticketServiceProvider;
    }

    /**
     * 要求 ticket 有效；任何失败都抛 4105
     */
    public void require(HttpServletRequest request, String ticket) {
        if (!consume(request, ticket)) {
            throw new ApiException(ErrorCode.CAPTCHA_INVALID,
                    ErrorCode.CAPTCHA_INVALID.getDefaultMessage());
        }
    }

    /**
     * 消费 ticket；失败返回 false（不抛异常）
     */
    public boolean consume(HttpServletRequest request, String ticket) {
        if (ticket == null || ticket.isBlank()) {
            return false;
        }
        CaptchaTicketService service = ticketServiceProvider.getIfAvailable();
        if (service == null) {
            log.warn("portal_captcha_ticket_service_unavailable");
            return false;
        }
        try {
            return service.consume(ticket.trim(), request);
        } catch (RuntimeException e) {
            log.warn("portal_captcha_ticket_consume_failed error={}", e.getClass().getSimpleName());
            return false;
        }
    }
}
