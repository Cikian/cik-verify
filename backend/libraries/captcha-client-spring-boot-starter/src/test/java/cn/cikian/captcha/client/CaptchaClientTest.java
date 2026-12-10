package cn.cikian.captcha.client;

import cn.cikian.captcha.client.security.CaptchaSigner;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 客户端 HTTP 行为测试：签名头、错误码透传、非预期响应映射
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
class CaptchaClientTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";
    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void shouldCallChallengeWithValidSignature() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/challenge", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            String timestamp = exchange.getRequestHeaders().getFirst(CaptchaSigner.HEADER_TIMESTAMP);
            String nonce = exchange.getRequestHeaders().getFirst(CaptchaSigner.HEADER_NONCE);
            String signature = exchange.getRequestHeaders().getFirst(CaptchaSigner.HEADER_SIGNATURE);
            String expected = CaptchaSigner.sign(SECRET, CaptchaSigner.canonical(
                    "POST", "/v1/challenge", timestamp, nonce, body));
            byte[] response;
            int status;
            if (!expected.equals(signature)) {
                status = 401;
                response = "{\"code\":4010,\"msg\":\"bad sign\",\"data\":null}".getBytes(StandardCharsets.UTF_8);
            } else {
                status = 200;
                response = "{\"code\":200,\"msg\":\"OK\",\"data\":{\"id\":\"demo-app_abc\",\"type\":\"SLIDER\"}}"
                        .getBytes(StandardCharsets.UTF_8);
            }
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        CaptchaClient client = new CaptchaClient(properties(server.getAddress().getPort()));
        ApiResult<Object> result = client.challenge("SLIDER", "1.2.3.4");
        assertEquals(200, result.code());
        assertTrue(result.data() instanceof java.util.Map);
        assertEquals("demo-app_abc", ((java.util.Map<?, ?>) result.data()).get("id"));
    }

    @Test
    void shouldPropagateServiceBusinessCode() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/verify", exchange -> {
            byte[] response = "{\"code\":4001,\"msg\":\"基础校验失败\",\"data\":null}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        CaptchaClient client = new CaptchaClient(properties(server.getAddress().getPort()));
        ApiResult<Object> result = client.verify("demo-app_abc", java.util.Map.of());
        assertEquals(4001, result.code());
    }

    @Test
    void shouldMapHttp401WithoutBodyTo4010() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/challenge", exchange -> {
            exchange.sendResponseHeaders(401, 0);
            exchange.close();
        });
        server.start();
        CaptchaClient client = new CaptchaClient(properties(server.getAddress().getPort()));
        assertEquals(4010, client.challenge("SLIDER", null).code());
    }

    private CaptchaClientProperties properties(int port) {
        CaptchaClientProperties properties = new CaptchaClientProperties();
        properties.setServiceUrl("http://127.0.0.1:" + port);
        properties.setAllowInsecureHttp(true);
        properties.setAppId("demo-app");
        properties.setAppSecret(SECRET);
        properties.setTicketStore("memory");
        return properties;
    }
}
