package cn.cikian.captcha.server.common;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 可信代理与真实 IP 解析测试：防止 X-Forwarded-For 伪造绕过白名单
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
class ClientIpResolverTest {

    @Test
    void shouldIgnoreForwardedForWhenRemoteIsNotTrusted() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("127.0.0.1/32"));
        assertEquals("203.0.113.9", resolver.resolve("203.0.113.9", "1.1.1.1"));
    }

    @Test
    void shouldTakeRightmostUntrustedAddress() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("127.0.0.1/32", "10.0.0.0/8"));
        assertEquals("203.0.113.9",
                resolver.resolve("127.0.0.1", "6.6.6.6, 203.0.113.9, 10.0.0.2"));
    }

    @Test
    void shouldFallbackToRemoteWhenForwardedForInvalid() {
        ClientIpResolver resolver = new ClientIpResolver(List.of("127.0.0.1/32"));
        assertEquals("127.0.0.1", resolver.resolve("127.0.0.1", "not-an-ip"));
    }

    @Test
    void shouldMatchIpv4AndIpv6Cidr() {
        assertTrue(ClientIpResolver.Cidr.parse("10.0.0.0/8").contains("10.1.2.3"));
        assertFalse(ClientIpResolver.Cidr.parse("10.0.0.0/8").contains("11.1.2.3"));
        assertTrue(ClientIpResolver.Cidr.parse("127.0.0.1/32").contains("127.0.0.1"));
        assertTrue(ClientIpResolver.Cidr.parse("::1/128").contains("::1"));
        assertTrue(ClientIpResolver.Cidr.parse("2001:db8::/32").contains("2001:db8::1"));
        assertFalse(ClientIpResolver.Cidr.parse("2001:db8::/32").contains("2001:db9::1"));
    }

    @Test
    void shouldRejectInvalidCidr() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> ClientIpResolver.Cidr.parse("300.1.1.1/24"));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> ClientIpResolver.Cidr.parse("10.0.0.0/99"));
    }
}
