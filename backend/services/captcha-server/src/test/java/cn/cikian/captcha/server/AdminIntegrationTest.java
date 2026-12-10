package cn.cikian.captcha.server;

import cn.cikian.captcha.server.support.RedisTestSupport;
import cn.cikian.captcha.server.support.TestHttp;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 管理面集成测试：独立端口、Token、IP 白名单、启停、轮换、用量、重载
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "captcha.local-cache-enabled=false",
        "captcha-server.admin.enabled=true",
        "captcha-server.admin.bind-address=127.0.0.1",
        "captcha-server.admin.allowed-ips="
})
class AdminIntegrationTest {

    private static final String TOKEN = "test-admin-token-0123456789abcdef0123456789";
    private static final int ADMIN_PORT = freePort();

    @DynamicPropertySource
    static void adminProperties(DynamicPropertyRegistry registry) {
        registry.add("captcha-server.admin.port", () -> ADMIN_PORT);
        registry.add("captcha-server.admin.token", () -> TOKEN);
    }

    @Value("${local.server.port}")
    private int businessPort;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void prepare() throws Exception {
        RedisTestSupport.flush();
        jdbcTemplate.update("DELETE FROM captcha_app WHERE app_id = 'crud-app'");
        // 每个用例开始前重置 demo 应用的密钥与启用状态，避免轮换/停用测试互相影响
        jdbcTemplate.update("""
                UPDATE captcha_app
                SET app_secret = ?, previous_secret = NULL, previous_secret_expires_at = NULL, enabled = 1
                WHERE app_id = 'demo-app'
                """, TestHttp.DEMO_SECRET);
        TestHttp.adminPost(ADMIN_PORT, "/admin/v1/reload", TOKEN);
    }

    @Test
    void shouldRejectMissingOrWrongToken() throws Exception {
        HttpResponse<String> missing = TestHttp.adminGet(ADMIN_PORT, "/admin/v1/apps", null);
        assertEquals(401, missing.statusCode());
        assertEquals(4011, JsonParser.parseString(missing.body()).getAsJsonObject().get("code").getAsInt());

        HttpResponse<String> wrong = TestHttp.adminGet(ADMIN_PORT, "/admin/v1/apps", "wrong-token");
        assertEquals(401, wrong.statusCode());
    }

    @Test
    void adminApiShouldNotBeReachableOnBusinessPort() throws Exception {
        HttpResponse<String> response = TestHttp.adminGet(businessPort, "/admin/v1/apps", TOKEN);
        assertEquals(404, response.statusCode());
    }

    @Test
    void shouldListAppsWithoutSecrets() throws Exception {
        HttpResponse<String> response = TestHttp.adminGet(ADMIN_PORT, "/admin/v1/apps", TOKEN);
        assertEquals(200, response.statusCode());
        assertFalse(response.body().contains(TestHttp.DEMO_SECRET));
        assertFalse(response.body().contains("appSecret"));
        JsonArray apps = JsonParser.parseString(response.body()).getAsJsonObject()
                .getAsJsonArray("data");
        assertEquals(1, apps.size());
        JsonObject app = apps.get(0).getAsJsonObject();
        assertEquals(TestHttp.DEMO_APP_ID, app.get("appId").getAsString());
        assertTrue(app.get("secretConfigured").getAsBoolean());
    }

    @Test
    void shouldRotateSecretAndPersistIt() throws Exception {
        HttpResponse<String> response = TestHttp.adminPost(ADMIN_PORT,
                "/admin/v1/apps/demo-app/rotate-secret", TOKEN);
        assertEquals(200, response.statusCode());
        JsonObject data = JsonParser.parseString(response.body()).getAsJsonObject()
                .getAsJsonObject("data");
        String secret = data.get("secret").getAsString();
        assertEquals(43, secret.length());
        assertEquals("current", data.get("secretType").getAsString());
        assertNotEquals(TestHttp.DEMO_SECRET, secret);
        assertTrue(response.headers().firstValue("Cache-Control").orElse("").contains("no-store"));
        assertEquals(secret, jdbcTemplate.queryForObject(
                "SELECT app_secret FROM captcha_app WHERE app_id = 'demo-app'", String.class));

        HttpResponse<String> list = TestHttp.adminGet(ADMIN_PORT, "/admin/v1/apps", TOKEN);
        assertFalse(list.body().contains(secret));
    }

    @Test
    void shouldToggleEnabledAndPersistState() throws Exception {
        HttpResponse<String> disabled = TestHttp.adminPost(ADMIN_PORT,
                "/admin/v1/apps/demo-app/disable", TOKEN);
        assertEquals(200, disabled.statusCode());
        JsonObject data = JsonParser.parseString(disabled.body()).getAsJsonObject()
                .getAsJsonObject("data");
        assertFalse(data.get("enabled").getAsBoolean());
        assertTrue(data.get("persisted").getAsBoolean());

        HttpResponse<String> challenge = TestHttp.signedPost(businessPort, "/v1/challenge", "{}");
        assertEquals(403, challenge.statusCode());
        assertEquals(4030, JsonParser.parseString(challenge.body()).getAsJsonObject()
                .get("code").getAsInt());

        HttpResponse<String> enabled = TestHttp.adminPost(ADMIN_PORT,
                "/admin/v1/apps/demo-app/enable", TOKEN);
        assertEquals(200, enabled.statusCode());
        assertEquals(200, TestHttp.signedPost(businessPort, "/v1/challenge", "{}").statusCode());
    }

    @Test
    void shouldReturnUsageSeries() throws Exception {
        LocalDate today = LocalDate.now();
        String path = "/admin/v1/apps/demo-app/usage?from=" + today.minusDays(2) + "&to=" + today;
        HttpResponse<String> response = TestHttp.adminGet(ADMIN_PORT, path, TOKEN);
        assertEquals(200, response.statusCode());
        JsonArray items = JsonParser.parseString(response.body()).getAsJsonObject()
                .getAsJsonObject("data").getAsJsonArray("items");
        assertEquals(3, items.size());
        assertTrue(items.get(0).getAsJsonObject().has("challenge"));
        assertTrue(items.get(0).getAsJsonObject().has("verify"));
    }

    @Test
    void shouldReloadConfig() throws Exception {
        HttpResponse<String> response = TestHttp.adminPost(ADMIN_PORT, "/admin/v1/reload", TOKEN);
        assertEquals(200, response.statusCode());
        JsonObject data = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("data");
        assertEquals(1, data.get("appCount").getAsInt());
    }

    @Test
    void overviewShouldReportServiceState() throws Exception {
        HttpResponse<String> response = TestHttp.adminGet(ADMIN_PORT, "/admin/v1/overview", TOKEN);
        assertEquals(200, response.statusCode());
        JsonObject data = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonObject("data");
        assertEquals(1, data.get("appCount").getAsInt());
        assertEquals(1, data.get("enabledAppCount").getAsInt());
        assertEquals("UP", data.get("redis").getAsString());
    }

    @Test
    void shouldCreateUpdateAndDeleteApp() throws Exception {
        String createBody = """
                {
                  "appId": "crud-app",
                  "enabled": true,
                  "allowedTypes": ["SLIDER", "ROTATE"],
                  "defaultType": "SLIDER",
                  "quotas": {"challengePerMinute": 10, "verifyPerMinute": 20, "challengePerDay": 1000},
                  "allowedIps": ["127.0.0.1/32"],
                  "ticketTtlSeconds": 120
                }
                """;
        HttpResponse<String> created = TestHttp.adminSend(ADMIN_PORT, "POST", "/admin/v1/apps",
                TOKEN, createBody);
        assertEquals(200, created.statusCode(), created.body());
        JsonObject createdData = JsonParser.parseString(created.body()).getAsJsonObject()
                .getAsJsonObject("data");
        String secret = createdData.get("secret").getAsString();
        assertEquals(43, secret.length());
        JsonObject createdApp = createdData.getAsJsonObject("app");
        assertEquals("crud-app", createdApp.get("appId").getAsString());
        assertEquals(120, createdApp.get("ticketTtlSeconds").getAsInt());
        assertEquals(2, createdApp.getAsJsonArray("allowedTypes").size());

        HttpResponse<String> challenge = TestHttp.signedPost(businessPort, "/v1/challenge",
                "crud-app", secret, UUID.randomUUID().toString().replace("-", ""),
                TestHttp.nowSeconds(), "{}");
        assertEquals(200, challenge.statusCode(), challenge.body());
        assertTrue(JsonParser.parseString(challenge.body()).getAsJsonObject()
                .getAsJsonObject("data").get("id").getAsString().startsWith("crud-app_"));

        HttpResponse<String> detail = TestHttp.adminGet(ADMIN_PORT, "/admin/v1/apps/crud-app", TOKEN);
        assertEquals(200, detail.statusCode());
        assertEquals("SLIDER", JsonParser.parseString(detail.body()).getAsJsonObject()
                .getAsJsonObject("data").get("defaultType").getAsString());

        String updateBody = """
                {
                  "enabled": false,
                  "allowedTypes": ["ROTATE"],
                  "defaultType": "ROTATE",
                  "quotas": {"challengePerMinute": 30, "verifyPerMinute": 40, "challengePerDay": 3000},
                  "allowedIps": [],
                  "ticketTtlSeconds": 90
                }
                """;
        HttpResponse<String> updated = TestHttp.adminSend(ADMIN_PORT, "PUT",
                "/admin/v1/apps/crud-app", TOKEN, updateBody);
        assertEquals(200, updated.statusCode(), updated.body());
        JsonObject updatedApp = JsonParser.parseString(updated.body()).getAsJsonObject()
                .getAsJsonObject("data");
        assertFalse(updatedApp.get("enabled").getAsBoolean());
        assertEquals("ROTATE", updatedApp.get("defaultType").getAsString());
        assertEquals(90, updatedApp.get("ticketTtlSeconds").getAsInt());
        assertEquals(3000, updatedApp.getAsJsonObject("quotas").get("challengePerDay").getAsInt());
        assertEquals(secret, jdbcTemplate.queryForObject(
                "SELECT app_secret FROM captcha_app WHERE app_id = 'crud-app'", String.class));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_app_type WHERE app_id = 'crud-app'", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_app_ip WHERE app_id = 'crud-app'", Integer.class));

        HttpResponse<String> deleted = TestHttp.adminSend(ADMIN_PORT, "DELETE",
                "/admin/v1/apps/crud-app", TOKEN, null);
        assertEquals(200, deleted.statusCode(), deleted.body());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_app WHERE app_id = 'crud-app'", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_app_type WHERE app_id = 'crud-app'", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_app_ip WHERE app_id = 'crud-app'", Integer.class));
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
