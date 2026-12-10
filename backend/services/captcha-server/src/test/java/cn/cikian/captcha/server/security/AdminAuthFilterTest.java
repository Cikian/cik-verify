package cn.cikian.captcha.server.security;

import cn.cikian.captcha.server.common.ClientIpResolver;
import cn.cikian.captcha.server.config.CaptchaServerProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * <p>
 * 管理面过滤器测试：端口隔离、IP 白名单、Token 常量时间校验
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
class AdminAuthFilterTest {

    private static final String TOKEN = "test-admin-token-0123456789abcdef0123456789";
    private static final int ADMIN_PORT = 8089;

    @Test
    void shouldRejectRequestsOnBusinessPort() throws Exception {
        MockHttpServletRequest request = request("127.0.0.1", 8088);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter(List.of("127.0.0.1/32")).doFilter(request, response, new MockFilterChain());
        assertEquals(404, response.getStatus());
    }

    @Test
    void shouldRejectIpOutsideAllowlist() throws Exception {
        MockHttpServletRequest request = request("203.0.113.9", ADMIN_PORT);
        request.addHeader("X-Admin-Token", TOKEN);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter(List.of("10.0.0.0/8")).doFilter(request, response, new MockFilterChain());
        assertEquals(403, response.getStatus());
        org.junit.jupiter.api.Assertions.assertTrue(response.getContentAsString().contains("4031"));
    }

    @Test
    void shouldRejectMissingOrWrongToken() throws Exception {
        MockHttpServletRequest missing = request("127.0.0.1", ADMIN_PORT);
        MockHttpServletResponse missingResponse = new MockHttpServletResponse();
        filter(List.of("127.0.0.1/32")).doFilter(missing, missingResponse, new MockFilterChain());
        assertEquals(401, missingResponse.getStatus());

        MockHttpServletRequest wrong = request("127.0.0.1", ADMIN_PORT);
        wrong.addHeader("X-Admin-Token", "wrong-token");
        MockHttpServletResponse wrongResponse = new MockHttpServletResponse();
        filter(List.of("127.0.0.1/32")).doFilter(wrong, wrongResponse, new MockFilterChain());
        assertEquals(401, wrongResponse.getStatus());
    }

    @Test
    void shouldPassWithValidTokenAndIp() throws Exception {
        MockHttpServletRequest request = request("127.0.0.1", ADMIN_PORT);
        request.addHeader("X-Admin-Token", TOKEN);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter(List.of("127.0.0.1/32")).doFilter(request, response, chain);
        assertEquals(200, response.getStatus());
        assertEquals("no-store", response.getHeader("Cache-Control"));
        org.junit.jupiter.api.Assertions.assertNotNull(chain.getRequest());
    }

    private AdminAuthFilter filter(List<String> allowedIps) {
        CaptchaServerProperties properties = new CaptchaServerProperties();
        properties.getAdmin().setEnabled(true);
        properties.getAdmin().setPort(ADMIN_PORT);
        properties.getAdmin().setToken(TOKEN);
        properties.getAdmin().setAllowedIps(allowedIps);
        return new AdminAuthFilter(properties, new ClientIpResolver(List.of()));
    }

    private MockHttpServletRequest request(String remoteAddr, int localPort) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/v1/apps");
        request.setRemoteAddr(remoteAddr);
        request.setLocalPort(localPort);
        return request;
    }
}
