package cn.cikian.captcha.server;

import cn.cikian.captcha.server.support.TestHttp;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 管理面客户用户与套餐集成测试：分页检索、详情、启停、套餐切换、套餐增删改与同步
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "captcha.local-cache-enabled=false",
        "captcha-server.admin.enabled=true",
        "captcha-server.admin.bind-address=127.0.0.1",
        "captcha-server.admin.allowed-ips="
})
class AdminUserIntegrationTest {

    private static final String TOKEN = "test-admin-token-0123456789abcdef0123456789";
    private static final int ADMIN_PORT = freePort();
    private static final String EMAIL = "admin-user-test@example.com";
    private static final String EMAIL_NICKNAME = "管理端测试用户";
    private static final String APP_ID = "admtest-user-app";
    private static final String PASSWORD_HASH = "pbkdf2$should-never-leak-0123456789";
    private static final String PLAN_PREFIX = "TESTPLAN";

    @DynamicPropertySource
    static void adminProperties(DynamicPropertyRegistry registry) {
        registry.add("captcha-server.admin.port", () -> ADMIN_PORT);
        registry.add("captcha-server.admin.token", () -> TOKEN);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long userId;

    @BeforeEach
    void prepare() throws Exception {
        cleanUp();
        jdbcTemplate.update("""
                INSERT INTO captcha_user
                    (email, password_hash, nickname, plan_code, status, email_verified_at)
                VALUES (?, ?, ?, 'TRIAL', 'ACTIVE', NOW())
                """, EMAIL, PASSWORD_HASH, EMAIL_NICKNAME);
        userId = jdbcTemplate.queryForObject("SELECT id FROM captcha_user WHERE email = ?",
                Long.class, EMAIL);
        jdbcTemplate.update("""
                        INSERT INTO captcha_app
                            (app_id, app_name, owner_user_id, plan_code, enabled, default_type,
                             ticket_ttl_seconds, app_secret, challenge_per_minute, verify_per_minute,
                             challenge_per_day)
                        VALUES (?, ?, ?, 'TRIAL', 1, 'SLIDER', 120, ?, 30, 60, 5000)
                        """, APP_ID, "门户测试应用", userId, TestHttp.DEMO_SECRET);
        jdbcTemplate.update("INSERT INTO captcha_app_type (app_id, captcha_type) VALUES (?, 'SLIDER')", APP_ID);
        jdbcTemplate.update("INSERT INTO captcha_app_type (app_id, captcha_type) VALUES (?, 'ROTATE')", APP_ID);
        assertEquals(200, TestHttp.adminPost(ADMIN_PORT, "/admin/v1/reload", TOKEN).statusCode());
    }

    @AfterEach
    void tearDown() throws Exception {
        cleanUp();
        TestHttp.adminPost(ADMIN_PORT, "/admin/v1/reload", TOKEN);
    }

    @Test
    void shouldPageUsersAndHidePasswordHash() throws Exception {
        HttpResponse<String> response = get("/admin/v1/users?keyword=" + EMAIL
                + "&page=1&size=1");
        assertEquals(200, response.statusCode(), response.body());
        JsonObject data = JsonParser.parseString(response.body()).getAsJsonObject()
                .getAsJsonObject("data");
        assertEquals(1, data.get("page").getAsInt());
        assertEquals(1, data.get("size").getAsInt());
        assertEquals(1, data.get("total").getAsInt());
        JsonObject user = data.getAsJsonArray("items").get(0).getAsJsonObject();
        assertEquals(userId, user.get("id").getAsLong());
        assertEquals(EMAIL, user.get("email").getAsString());
        assertEquals(EMAIL_NICKNAME, user.get("nickname").getAsString());
        assertEquals("TRIAL", user.get("planCode").getAsString());
        assertEquals("体验版", user.get("planName").getAsString());
        assertEquals("ACTIVE", user.get("status").getAsString());
        assertTrue(user.get("emailVerified").getAsBoolean());
        assertEquals(1, user.get("appCount").getAsInt());
        assertNotNull(user.get("createdAt"));
        assertFalse(response.body().contains("password"));
        assertFalse(response.body().contains(PASSWORD_HASH));

        HttpResponse<String> secondPage = get("/admin/v1/users?keyword=" + EMAIL + "&page=2&size=1");
        assertEquals(0, JsonParser.parseString(secondPage.body()).getAsJsonObject()
                .getAsJsonObject("data").getAsJsonArray("items").size());

        HttpResponse<String> invalidStatus = get("/admin/v1/users?status=BAD");
        assertEquals(400, invalidStatus.statusCode(), invalidStatus.body());
    }

    @Test
    void shouldReturnUserDetailWithOwnedApps() throws Exception {
        HttpResponse<String> response = get("/admin/v1/users/" + userId);
        assertEquals(200, response.statusCode(), response.body());
        JsonObject data = JsonParser.parseString(response.body()).getAsJsonObject()
                .getAsJsonObject("data");
        assertEquals(EMAIL, data.getAsJsonObject("user").get("email").getAsString());
        JsonArray apps = data.getAsJsonArray("apps");
        assertEquals(1, apps.size());
        JsonObject app = apps.get(0).getAsJsonObject();
        assertEquals(APP_ID, app.get("appId").getAsString());
        assertEquals("门户测试应用", app.get("name").getAsString());
        assertTrue(app.get("enabled").getAsBoolean());
        assertEquals("TRIAL", app.get("planCode").getAsString());
        assertFalse(app.get("createdAt").isJsonNull());

        HttpResponse<String> missing = get("/admin/v1/users/999999999");
        assertEquals(404, missing.statusCode(), missing.body());
        assertEquals(4107, JsonParser.parseString(missing.body()).getAsJsonObject()
                .get("code").getAsInt());
    }

    @Test
    void shouldDisableAndEnableUserWithAudit() throws Exception {
        HttpResponse<String> disabled = TestHttp.adminPost(ADMIN_PORT,
                "/admin/v1/users/" + userId + "/disable", TOKEN);
        assertEquals(200, disabled.statusCode(), disabled.body());
        assertEquals("DISABLED", JsonParser.parseString(disabled.body()).getAsJsonObject()
                .getAsJsonObject("data").get("status").getAsString());
        assertEquals("DISABLED", jdbcTemplate.queryForObject(
                "SELECT status FROM captcha_user WHERE id = ?", String.class, userId));
        assertEquals(1, jdbcTemplate.queryForObject("""
                        SELECT COUNT(*) FROM captcha_audit_log
                        WHERE action = 'USER_DISABLE' AND actor = 'ADMIN' AND email = ?
                        """, Integer.class, EMAIL));
        assertEquals("127.0.0.1", jdbcTemplate.queryForObject("""
                        SELECT ip FROM captcha_audit_log
                        WHERE action = 'USER_DISABLE' AND email = ?
                        """, String.class, EMAIL));

        HttpResponse<String> enabled = TestHttp.adminPost(ADMIN_PORT,
                "/admin/v1/users/" + userId + "/enable", TOKEN);
        assertEquals(200, enabled.statusCode(), enabled.body());
        assertEquals("ACTIVE", JsonParser.parseString(enabled.body()).getAsJsonObject()
                .getAsJsonObject("data").get("status").getAsString());
        assertEquals(1, jdbcTemplate.queryForObject("""
                        SELECT COUNT(*) FROM captcha_audit_log
                        WHERE action = 'USER_ENABLE' AND actor = 'ADMIN' AND email = ?
                        """, Integer.class, EMAIL));
    }

    @Test
    void shouldChangeUserPlanAndSyncOwnedApps() throws Exception {
        HttpResponse<String> response = TestHttp.adminSend(ADMIN_PORT, "PUT",
                "/admin/v1/users/" + userId + "/plan", TOKEN, "{\"planCode\":\"PRO\"}");
        assertEquals(200, response.statusCode(), response.body());
        JsonObject data = JsonParser.parseString(response.body()).getAsJsonObject()
                .getAsJsonObject("data");
        JsonObject user = data.getAsJsonObject("user");
        assertEquals("PRO", user.get("planCode").getAsString());
        assertEquals("专业版", user.get("planName").getAsString());
        assertEquals(1, data.get("syncedApps").getAsInt());

        assertEquals("PRO", jdbcTemplate.queryForObject(
                "SELECT plan_code FROM captcha_user WHERE id = ?", String.class, userId));
        assertEquals("PRO", jdbcTemplate.queryForObject(
                "SELECT plan_code FROM captcha_app WHERE app_id = ?", String.class, APP_ID));
        assertEquals(300, jdbcTemplate.queryForObject(
                "SELECT challenge_per_minute FROM captcha_app WHERE app_id = ?",
                Integer.class, APP_ID));
        assertEquals(5, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_app_type WHERE app_id = ?", Integer.class, APP_ID));
        assertEquals(1, jdbcTemplate.queryForObject("""
                        SELECT COUNT(*) FROM captcha_audit_log
                        WHERE action = 'USER_PLAN_CHANGE' AND actor = 'ADMIN' AND email = ?
                        """, Integer.class, EMAIL));

        HttpResponse<String> unknownPlan = TestHttp.adminSend(ADMIN_PORT, "PUT",
                "/admin/v1/users/" + userId + "/plan", TOKEN, "{\"planCode\":\"NOPE\"}");
        assertEquals(200, unknownPlan.statusCode(), unknownPlan.body());
        assertEquals(4109, JsonParser.parseString(unknownPlan.body()).getAsJsonObject()
                .get("code").getAsInt());

        HttpResponse<String> blankPlan = TestHttp.adminSend(ADMIN_PORT, "PUT",
                "/admin/v1/users/" + userId + "/plan", TOKEN, "{}");
        assertEquals(400, blankPlan.statusCode(), blankPlan.body());
    }

    @Test
    void shouldCreateUpdateAndSyncPlan() throws Exception {
        String created = TestHttp.adminSend(ADMIN_PORT, "POST", "/admin/v1/plans", TOKEN, """
                {
                  "code": "TESTPLAN1",
                  "name": "测试套餐",
                  "description": "集成测试套餐",
                  "maxApps": 2,
                  "allowedTypes": ["SLIDER", "ROTATE"],
                  "quotas": {"challengePerMinute": 10, "verifyPerMinute": 20, "challengePerDay": 1000},
                  "ticketTtlSeconds": 120,
                  "enabled": true,
                  "sortOrder": 90
                }
                """).body();
        JsonObject createdPlan = JsonParser.parseString(created).getAsJsonObject()
                .getAsJsonObject("data");
        assertEquals("TESTPLAN1", createdPlan.get("code").getAsString());
        assertEquals(2, createdPlan.getAsJsonArray("allowedTypes").size());
        assertEquals(0, createdPlan.get("userCount").getAsInt());
        assertEquals(0, createdPlan.get("appCount").getAsInt());
        assertFalse(createdPlan.get("builtin").getAsBoolean());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_plan WHERE plan_code = 'TESTPLAN1'", Integer.class));

        // 把测试用户与自有应用挂到新套餐上，验证更新套餐时同步门户应用
        jdbcTemplate.update("UPDATE captcha_user SET plan_code = 'TESTPLAN1' WHERE id = ?", userId);
        jdbcTemplate.update("UPDATE captcha_app SET plan_code = 'TESTPLAN1' WHERE app_id = ?", APP_ID);
        TestHttp.adminPost(ADMIN_PORT, "/admin/v1/reload", TOKEN);

        HttpResponse<String> updated = TestHttp.adminSend(ADMIN_PORT, "PUT",
                "/admin/v1/plans/TESTPLAN1", TOKEN, """
                        {
                          "name": "测试套餐-更新",
                          "description": "更新后的配置",
                          "maxApps": 3,
                          "allowedTypes": ["SLIDER", "ROTATE", "CONCAT"],
                          "quotas": {"challengePerMinute": 40, "verifyPerMinute": 80, "challengePerDay": 4000},
                          "ticketTtlSeconds": 150,
                          "sortOrder": 91
                        }
                        """);
        assertEquals(200, updated.statusCode(), updated.body());
        JsonObject updateData = JsonParser.parseString(updated.body()).getAsJsonObject()
                .getAsJsonObject("data");
        assertEquals(1, updateData.get("syncedApps").getAsInt());
        JsonObject plan = updateData.getAsJsonObject("plan");
        assertEquals("测试套餐-更新", plan.get("name").getAsString());
        assertEquals(3, plan.get("maxApps").getAsInt());
        assertEquals(150, plan.get("ticketTtlSeconds").getAsInt());
        assertEquals(1, plan.get("userCount").getAsInt());
        assertEquals(1, plan.get("appCount").getAsInt());

        assertEquals(40, jdbcTemplate.queryForObject(
                "SELECT challenge_per_minute FROM captcha_app WHERE app_id = ?",
                Integer.class, APP_ID));
        assertEquals(150, jdbcTemplate.queryForObject(
                "SELECT ticket_ttl_seconds FROM captcha_app WHERE app_id = ?",
                Integer.class, APP_ID));
        assertEquals(3, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_app_type WHERE app_id = ?", Integer.class, APP_ID));
        assertEquals(1, jdbcTemplate.queryForObject("""
                        SELECT COUNT(*) FROM captcha_audit_log
                        WHERE action = 'PLAN_UPDATE' AND target = 'TESTPLAN1'
                        """, Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject("""
                        SELECT COUNT(*) FROM captcha_audit_log
                        WHERE action = 'PLAN_CREATE' AND target = 'TESTPLAN1'
                        """, Integer.class));

        HttpResponse<String> list = get("/admin/v1/plans");
        assertTrue(list.body().contains("TESTPLAN1"));
        assertTrue(list.body().contains("TRIAL"));
    }

    @Test
    void shouldToggleAndDeletePlanWithGuards() throws Exception {
        TestHttp.adminSend(ADMIN_PORT, "POST", "/admin/v1/plans", TOKEN, """
                {
                  "code": "TESTPLAN2",
                  "name": "待删除套餐",
                  "maxApps": 1,
                  "allowedTypes": ["SLIDER"],
                  "quotas": {"challengePerMinute": 5, "verifyPerMinute": 10, "challengePerDay": 100},
                  "ticketTtlSeconds": 60
                }
                """);

        HttpResponse<String> disabled = TestHttp.adminPost(ADMIN_PORT,
                "/admin/v1/plans/TESTPLAN2/disable", TOKEN);
        assertEquals(200, disabled.statusCode(), disabled.body());
        assertFalse(JsonParser.parseString(disabled.body()).getAsJsonObject()
                .getAsJsonObject("data").get("enabled").getAsBoolean());
        HttpResponse<String> enabled = TestHttp.adminPost(ADMIN_PORT,
                "/admin/v1/plans/TESTPLAN2/enable", TOKEN);
        assertTrue(JsonParser.parseString(enabled.body()).getAsJsonObject()
                .getAsJsonObject("data").get("enabled").getAsBoolean());

        HttpResponse<String> deleted = TestHttp.adminSend(ADMIN_PORT, "DELETE",
                "/admin/v1/plans/TESTPLAN2", TOKEN, null);
        assertEquals(200, deleted.statusCode(), deleted.body());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_plan WHERE plan_code = 'TESTPLAN2'", Integer.class));

        // 内置套餐禁止删除；TRIAL 禁止停用
        HttpResponse<String> builtinDelete = TestHttp.adminSend(ADMIN_PORT, "DELETE",
                "/admin/v1/plans/TRIAL", TOKEN, null);
        assertEquals(400, builtinDelete.statusCode(), builtinDelete.body());
        HttpResponse<String> trialDisable = TestHttp.adminPost(ADMIN_PORT,
                "/admin/v1/plans/TRIAL/disable", TOKEN);
        assertEquals(400, trialDisable.statusCode(), trialDisable.body());

        assertEquals(1, jdbcTemplate.queryForObject("""
                        SELECT COUNT(*) FROM captcha_audit_log
                        WHERE action = 'PLAN_DELETE' AND target = 'TESTPLAN2'
                        """, Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject("""
                        SELECT COUNT(*) FROM captcha_audit_log
                        WHERE action = 'PLAN_DISABLE' AND target = 'TESTPLAN2'
                        """, Integer.class));
    }

    private void cleanUp() {
        jdbcTemplate.update("DELETE FROM captcha_app_type WHERE app_id = ?", APP_ID);
        jdbcTemplate.update("DELETE FROM captcha_app_ip WHERE app_id = ?", APP_ID);
        jdbcTemplate.update("DELETE FROM captcha_app WHERE app_id = ?", APP_ID);
        jdbcTemplate.update("DELETE FROM captcha_user WHERE email = ?", EMAIL);
        jdbcTemplate.update("DELETE FROM captcha_plan WHERE plan_code LIKE ?", PLAN_PREFIX + "%");
        jdbcTemplate.update("""
                DELETE FROM captcha_audit_log
                WHERE email = ? OR target = ? OR target LIKE ?
                """, EMAIL, EMAIL, "TESTPLAN%");
    }

    private HttpResponse<String> get(String path) throws Exception {
        return TestHttp.adminGet(ADMIN_PORT, path, TOKEN);
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
