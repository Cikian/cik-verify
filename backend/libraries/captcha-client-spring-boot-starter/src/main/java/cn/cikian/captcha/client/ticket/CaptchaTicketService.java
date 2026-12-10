package cn.cikian.captcha.client.ticket;

import cn.cikian.captcha.client.CaptchaClientProperties;
import cn.cikian.captcha.client.security.CaptchaSigner;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;

/**
 * <p>
 * ticket 签发与消费：一次性、绑定 IP（可选 UA），消费失败一律 fail-closed
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class CaptchaTicketService {

    private static final Logger log = LoggerFactory.getLogger(CaptchaTicketService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final CaptchaClientProperties properties;
    private final TicketStore ticketStore;
    private final Clock clock;

    public CaptchaTicketService(CaptchaClientProperties properties, TicketStore ticketStore) {
        this(properties, ticketStore, Clock.systemUTC());
    }

    CaptchaTicketService(CaptchaClientProperties properties, TicketStore ticketStore, Clock clock) {
        this.properties = properties;
        this.ticketStore = ticketStore;
        this.clock = clock;
    }

    public String issue(HttpServletRequest request) {
        return issue(resolveClientIp(request), userAgent(request));
    }

    public String issue(String clientIp, String userAgent) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        TicketValue value = new TicketValue(clientIp == null ? "" : clientIp,
                hashUserAgent(userAgent), clock.millis());
        ticketStore.save(properties.getAppId(), ticket, value,
                Duration.ofSeconds(properties.getTicketTtlSeconds()));
        return ticket;
    }

    public boolean consume(String ticket, HttpServletRequest request) {
        return consume(ticket, resolveClientIp(request), userAgent(request));
    }

    public boolean consume(String ticket, String clientIp, String userAgent) {
        if (!isWellFormed(ticket)) {
            return false;
        }
        try {
            TicketValue value = ticketStore.consume(properties.getAppId(), ticket);
            return matches(value, clientIp, userAgent);
        } catch (TicketStoreUnavailableException e) {
            log.error("captcha_ticket_consume_failed appId={} error={}", properties.getAppId(),
                    e.getCause() == null ? e.getMessage() : e.getCause().getClass().getSimpleName());
            return false;
        }
    }

    public boolean peek(String ticket, HttpServletRequest request) {
        return peek(ticket, resolveClientIp(request), userAgent(request));
    }

    public boolean peek(String ticket, String clientIp, String userAgent) {
        if (!isWellFormed(ticket)) {
            return false;
        }
        try {
            return matches(ticketStore.peek(properties.getAppId(), ticket), clientIp, userAgent);
        } catch (TicketStoreUnavailableException e) {
            log.error("captcha_ticket_peek_failed appId={} error={}", properties.getAppId(),
                    e.getCause() == null ? e.getMessage() : e.getCause().getClass().getSimpleName());
            return false;
        }
    }

    public String resolveClientIp(HttpServletRequest request) {
        if (properties.isTrustForwardedFor()) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                int comma = forwarded.indexOf(',');
                return (comma < 0 ? forwarded : forwarded.substring(0, comma)).trim();
            }
        }
        return request.getRemoteAddr();
    }

    private boolean matches(TicketValue value, String clientIp, String userAgent) {
        if (value == null) {
            return false;
        }
        String ip = clientIp == null ? "" : clientIp;
        if (!ip.equals(value.ip() == null ? "" : value.ip())) {
            return false;
        }
        return !properties.isTicketBindUa()
                || value.uaHash().equals(hashUserAgent(userAgent));
    }

    private boolean isWellFormed(String ticket) {
        return ticket != null && ticket.matches("^[A-Za-z0-9_-]{43}$");
    }

    private String hashUserAgent(String userAgent) {
        return CaptchaSigner.sha256Hex(userAgent == null ? "" : userAgent);
    }

    private String userAgent(HttpServletRequest request) {
        return request.getHeader("User-Agent");
    }
}
