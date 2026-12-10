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
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 管理面操作审计查询集成测试：关键字/动作/日期过滤、分页、倒序与参数校验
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
class AdminAuditIntegrationTest {

    private static final String TOKEN = "test-admin-token-0123456789abcdef0123456789";
    private static final int ADMIN_PORT = freePort();

    @DynamicPropertySource
    static void adminProperties(DynamicPropertyRegistry registry) {
        registry.add("captcha-server.admin.port", () -> ADMIN_PORT);
        registry.add("captcha-server.admin.token", () -> TOKEN);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String marker;
    private String email;
    private LocalDate today;

    @BeforeEach
    void prepare() {
        marker = "audit-test-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        email = marker + "@example.com";
        today = LocalDate.now();
        cleanUp();
        // 按时间从早到晚插入，保证 id 顺序与时间顺序一致（接口按时间倒序返回）
        insert(today.minusDays(100), LocalTime.NOON, "USER_LOGIN_FAILED", "SYSTEM",
                marker + "-t1", null, "198.51.100.7");
        insert(today.minusDays(1), LocalTime.NOON, "USER_ENABLE", "ADMIN",
                marker + "-t2", null, "198.51.100.8");
        insert(today, LocalTime.of(0, 0, 1), "USER_LOGIN", "USER",
                marker + "-t3", null, "203.0.113.10");
        insert(today, LocalTime.of(0, 0, 2), "APP_CREATE", "USER",
                marker + "-t4", "detail-text", "203.0.113.11");
    }

    @AfterEach
    void tearDown() {
        cleanUp();
    }

    @Test
    void shouldSearchAuditWithLabelsAndTimeDescOrder() throws Exception {
        HttpResponse<String> response = get("/admin/v1/audit?keyword=" + marker + "&page=1&size=10");
        assertEquals(200, response.statusCode(), response.body());
        JsonObject data = JsonParser.parseString(response.body()).getAsJsonObject()
                .getAsJsonObject("data");
        assertEquals(1, data.get("page").getAsInt());
        assertEquals(10, data.get("size").getAsInt());
        assertEquals(4, data.get("total").getAsInt());
        JsonArray items = data.getAsJsonArray("items");
        assertEquals(4, items.size());

        JsonObject newest = items.get(0).getAsJsonObject();
        assertEquals("APP_CREATE", newest.get("action").getAsString());
        assertEquals("创建应用", newest.get("actionLabel").getAsString());
        assertEquals(email, newest.get("email").getAsString());
        assertEquals("USER", newest.get("actor").getAsString());
        assertEquals(marker + "-t4", newest.get("target").getAsString());
        assertEquals("203.0.113.11", newest.get("ip").getAsString());
        assertEquals("detail-text", newest.get("detail").getAsString());
        assertTrue(newest.get("createdAt").getAsString()
                .matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}[+-]\\d{2}:\\d{2}"));

        JsonObject second = items.get(1).getAsJsonObject();
        assertEquals("USER_LOGIN", second.get("action").getAsString());
        assertEquals("登录", second.get("actionLabel").getAsString());
        assertEquals(marker + "-t3", second.get("target").getAsString());

        // 按时间倒序：最后一条是最早的记录
        assertEquals("USER_LOGIN_FAILED", items.get(3).getAsJsonObject()
                .get("action").getAsString());
        assertEquals("登录失败", items.get(3).getAsJsonObject()
                .get("actionLabel").getAsString());
    }

    @Test
    void shouldFilterByActionAndDateRange() throws Exception {
        HttpResponse<String> byAction = get("/admin/v1/audit?keyword=" + marker
                + "&action=USER_LOGIN");
        assertEquals(200, byAction.statusCode(), byAction.body());
        JsonObject actionData = JsonParser.parseString(byAction.body()).getAsJsonObject()
                .getAsJsonObject("data");
        assertEquals(1, actionData.get("total").getAsInt());
        assertEquals("USER_LOGIN", actionData.getAsJsonArray("items").get(0)
                .getAsJsonObject().get("action").getAsString());

        // to 含当天：今天 00:00:01 与 00:00:02 两条都应命中
        HttpResponse<String> todayOnly = get("/admin/v1/audit?keyword=" + marker
                + "&from=" + today + "&to=" + today);
        assertEquals(200, todayOnly.statusCode(), todayOnly.body());
        assertEquals(2, JsonParser.parseString(todayOnly.body()).getAsJsonObject()
                .getAsJsonObject("data").get("total").getAsInt());

        // 恰好 90 天跨度允许
        HttpResponse<String> ninetyDays = get("/admin/v1/audit?keyword=" + marker
                + "&from=" + today.minusDays(100) + "&to=" + today.minusDays(10));
        assertEquals(200, ninetyDays.statusCode(), ninetyDays.body());
        assertEquals(1, JsonParser.parseString(ninetyDays.body()).getAsJsonObject()
                .getAsJsonObject("data").get("total").getAsInt());
    }

    @Test
    void shouldPageAuditResults() throws Exception {
        HttpResponse<String> first = get("/admin/v1/audit?keyword=" + marker + "&page=1&size=2");
        assertEquals(200, first.statusCode(), first.body());
        JsonObject firstData = JsonParser.parseString(first.body()).getAsJsonObject()
                .getAsJsonObject("data");
        assertEquals(4, firstData.get("total").getAsInt());
        assertEquals(2, firstData.getAsJsonArray("items").size());

        HttpResponse<String> second = get("/admin/v1/audit?keyword=" + marker + "&page=2&size=2");
        JsonArray secondItems = JsonParser.parseString(second.body()).getAsJsonObject()
                .getAsJsonObject("data").getAsJsonArray("items");
        assertEquals(2, secondItems.size());
        JsonObject lastOfFirst = firstData.getAsJsonArray("items").get(1).getAsJsonObject();
        assertTrue(lastOfFirst.get("id").getAsLong() > secondItems.get(0).getAsJsonObject()
                .get("id").getAsLong());

        HttpResponse<String> third = get("/admin/v1/audit?keyword=" + marker + "&page=3&size=2");
        assertEquals(0, JsonParser.parseString(third.body()).getAsJsonObject()
                .getAsJsonObject("data").getAsJsonArray("items").size());
    }

    @Test
    void shouldRejectInvalidDateParams() throws Exception {
        HttpResponse<String> badFormat = get("/admin/v1/audit?from=2026/01/01");
        assertEquals(400, badFormat.statusCode(), badFormat.body());
        assertEquals(403, JsonParser.parseString(badFormat.body()).getAsJsonObject()
                .get("code").getAsInt());
        assertTrue(badFormat.body().contains("yyyy-MM-dd"));

        HttpResponse<String> tooWide = get("/admin/v1/audit?from=" + today.minusDays(100)
                + "&to=" + today);
        assertEquals(400, tooWide.statusCode(), tooWide.body());
        assertTrue(tooWide.body().contains("90"));

        HttpResponse<String> reversed = get("/admin/v1/audit?from=" + today
                + "&to=" + today.minusDays(1));
        assertEquals(400, reversed.statusCode(), reversed.body());

        HttpResponse<String> emptyRange = get("/admin/v1/audit?from=&to=");
        assertEquals(200, emptyRange.statusCode(), emptyRange.body());
        assertNotNull(JsonParser.parseString(emptyRange.body()).getAsJsonObject()
                .getAsJsonObject("data").get("total"));
    }

    private void insert(LocalDate date, LocalTime time, String action, String actor,
                        String target, String detail, String ip) {
        jdbcTemplate.update("""
                        INSERT INTO captcha_audit_log
                            (email, actor, action, target, detail, ip, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """, email, actor, action, target, detail, ip,
                Timestamp.valueOf(LocalDateTime.of(date, time)));
    }

    private void cleanUp() {
        jdbcTemplate.update("DELETE FROM captcha_audit_log WHERE email = ?", email);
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
