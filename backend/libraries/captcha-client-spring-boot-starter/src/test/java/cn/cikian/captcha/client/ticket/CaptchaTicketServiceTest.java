package cn.cikian.captcha.client.ticket;

import cn.cikian.captcha.client.CaptchaClientProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * ticket 服务测试：一次性、IP/UA 绑定、过期
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
class CaptchaTicketServiceTest {

    @Test
    void shouldIssueAndConsumeOnce() {
        CaptchaTicketService service = service(Clock.systemUTC());
        MockHttpServletRequest request = request("1.2.3.4", "UA-1");
        String ticket = service.issue(request);
        assertEquals(43, ticket.length());
        assertTrue(service.consume(ticket, request));
        assertFalse(service.consume(ticket, request));
    }

    @Test
    void shouldRejectDifferentIpOrUa() {
        CaptchaTicketService service = service(Clock.systemUTC());
        MockHttpServletRequest request = request("1.2.3.4", "UA-1");
        String ticket = service.issue(request);

        MockHttpServletRequest otherIp = request("5.6.7.8", "UA-1");
        assertFalse(service.consume(ticket, otherIp));

        String second = service.issue(request);
        MockHttpServletRequest otherUa = request("1.2.3.4", "UA-2");
        assertFalse(service.consume(second, otherUa));
    }

    @Test
    void shouldExpireTicket() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        CaptchaTicketService service = service(clock);
        MockHttpServletRequest request = request("1.2.3.4", "UA-1");
        String ticket = service.issue(request);
        clock.advanceSeconds(31);
        assertFalse(service.consume(ticket, request));
    }

    @Test
    void shouldRejectMalformedTicket() {
        CaptchaTicketService service = service(Clock.systemUTC());
        assertFalse(service.consume("bad ticket", request("1.2.3.4", "UA-1")));
        assertFalse(service.consume(null, request("1.2.3.4", "UA-1")));
    }

    private CaptchaTicketService service(Clock clock) {
        CaptchaClientProperties properties = new CaptchaClientProperties();
        properties.setServiceUrl("https://captcha.example.com");
        properties.setAppId("demo-app");
        properties.setAppSecret("0123456789abcdef0123456789abcdef");
        properties.setTicketStore("memory");
        properties.setTicketTtlSeconds(30);
        properties.validate();
        return new CaptchaTicketService(properties, new MemoryTicketStore(clock), clock);
    }

    private MockHttpServletRequest request(String ip, String userAgent) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(ip);
        request.addHeader("User-Agent", userAgent);
        return request;
    }

    private static final class MutableClock extends Clock {
        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advanceSeconds(long seconds) {
            instant = instant.plusSeconds(seconds);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
