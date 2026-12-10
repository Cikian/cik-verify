package cn.cikian.captcha.server;

import cn.cikian.captcha.server.support.RedisTestSupport;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 管理端用户名密码登录集成测试：登录、会话鉴权、me/logout、错误密码与登录限流
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/20
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "captcha.local-cache-enabled=false",
        "captcha-server.admin.enabled=true",
        "captcha-server.admin.bind-address=127.0.0.1",
        "captcha-server.admin.allowed-ips=",
        "captcha-server.admin.username=admin",
        "captcha-server.admin.password=TestAdminPass123",
        "captcha-server.admin.token=",
        "captcha-server.admin.session-ttl-hours=1",
        "captcha-server.admin.login-max-attempts=5",
        "captcha-server.admin.login-lock-minutes=5"
})
class AdminLoginIntegrationTest {

    private static final int ADMIN_PORT = freePort();
    private static final String USERNAME = "admin";
    private static final String PASSWORD = "TestAdminPass123";
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    @DynamicPropertySource
    static void adminProperties(DynamicPropertyRegistry registry) {
        registry.add("captcha-server.admin.port", () -> ADMIN_PORT);
    }

    @BeforeEach
    void prepare() {
        RedisTestSupport.flush();
    }

    @Test
    void shouldLoginUseSessionAndLogout() throws Exception {
        HttpResponse<String> login = login(USERNAME, PASSWORD);
        assertEquals(200, login.statusCode(), login.body());
        JsonObject loginData = JsonParser.parseString(login.body()).getAsJsonObject()
                .getAsJsonObject("data");
        String token = loginData.get("token").getAsString();
        assertTrue(token.length() >= 32);
        assertEquals(USERNAME, loginData.get("username").getAsString());
        assertNotNull(loginData.get("expiresAt").getAsString());

        HttpResponse<String> apps = sessionGet("/admin/v1/apps", token);
        assertEquals(200, apps.statusCode(), apps.body());
        assertFalse(apps.body().contains("appSecret"));

        HttpResponse<String> me = sessionGet("/admin/v1/auth/me", token);
        assertEquals(200, me.statusCode(), me.body());
        assertEquals(USERNAME, JsonParser.parseString(me.body()).getAsJsonObject()
                .getAsJsonObject("data").get("username").getAsString());

        HttpResponse<String> logout = sessionPost("/admin/v1/auth/logout", token);
        assertEquals(200, logout.statusCode(), logout.body());

        HttpResponse<String> afterLogout = sessionGet("/admin/v1/apps", token);
        assertEquals(401, afterLogout.statusCode());
    }

    @Test
    void shouldRejectWrongPasswordAndRateLimit() throws Exception {
        HttpResponse<String> wrong = login(USERNAME, "wrong-password");
        assertEquals(401, wrong.statusCode(), wrong.body());
        assertEquals(4011, JsonParser.parseString(wrong.body()).getAsJsonObject()
                .get("code").getAsInt());

        // 前 5 次失败返回 401，第 6 次触发限流 429
        for (int i = 0; i < 4; i++) {
            login(USERNAME, "wrong-password");
        }
        HttpResponse<String> locked = login(USERNAME, "wrong-password");
        assertEquals(429, locked.statusCode(), locked.body());
        assertEquals(4291, JsonParser.parseString(locked.body()).getAsJsonObject()
                .get("code").getAsInt());
        HttpResponse<String> blockedCorrect = login(USERNAME, PASSWORD);
        assertEquals(429, blockedCorrect.statusCode(), "限流后正确密码同样应被暂时拒绝");
    }

    @Test
    void shouldRejectRequestsWithoutToken() throws Exception {
        HttpResponse<String> response = sessionGet("/admin/v1/apps", null);
        assertEquals(401, response.statusCode());
    }

    private HttpResponse<String> login(String username, String password) throws Exception {
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        HttpRequest request = HttpRequest.newBuilder(adminUri("/admin/v1/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .timeout(Duration.ofSeconds(10))
                .build();
        return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> sessionGet(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(adminUri(path))
                .GET().timeout(Duration.ofSeconds(10));
        if (token != null) {
            builder.header("X-Admin-Session", token);
        }
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> sessionPost(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(adminUri(path))
                .POST(HttpRequest.BodyPublishers.noBody()).timeout(Duration.ofSeconds(10));
        if (token != null) {
            builder.header("X-Admin-Session", token);
        }
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI adminUri(String path) {
        return URI.create("http://127.0.0.1:" + ADMIN_PORT + path);
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
