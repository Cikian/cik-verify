package cn.cikian.captcha.server;

import cn.cikian.captcha.application.ImageCaptchaApplication;
import cn.cikian.captcha.cache.CacheStore;
import cn.cikian.captcha.common.AnyMap;
import cn.cikian.captcha.server.support.RedisTestSupport;
import cn.cikian.captcha.server.support.TestHttp;
import cn.cikian.captcha.validator.impl.SimpleImageCaptchaValidator;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 对下游 API 的集成测试：签名、防重放、多租户、生成/校验全链路与负向安全用例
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
        "captcha-server.admin.enabled=false"
})
class ApiIntegrationTest {

    private static final Gson GSON = new Gson();

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private ImageCaptchaApplication imageCaptchaApplication;

    @BeforeEach
    void cleanRedis() {
        RedisTestSupport.flush();
    }

    @Test
    void challengeShouldReturnCaptchaWithTenantId() throws Exception {
        HttpResponse<String> response = TestHttp.signedPost(port, "/v1/challenge", "{}");
        assertEquals(200, response.statusCode());
        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals(200, json.get("code").getAsInt());
        JsonObject data = json.getAsJsonObject("data");
        assertTrue(data.get("id").getAsString().startsWith(TestHttp.DEMO_APP_ID + "_"));
        assertEquals("SLIDER", data.get("type").getAsString());
        assertTrue(data.get("backgroundImage").getAsString().startsWith("data:image/"));
        assertTrue(data.get("backgroundImageWidth").getAsInt() > 0);
    }

    @Test
    void challengeShouldGenerateWordImageClickWithConfiguredFont() throws Exception {
        HttpResponse<String> response = TestHttp.signedPost(port, "/v1/challenge",
                "{\"type\":\"WORD_IMAGE_CLICK\"}");
        assertEquals(200, response.statusCode(), response.body());
        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals(200, json.get("code").getAsInt(), response.body());
        assertEquals("WORD_IMAGE_CLICK", json.getAsJsonObject("data").get("type").getAsString());
    }

    @Test
    void challengeShouldRejectUnsupportedType() throws Exception {
        HttpResponse<String> response = TestHttp.signedPost(port, "/v1/challenge",
                "{\"type\":\"UNKNOWN\"}");
        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals(200, response.statusCode());
        assertEquals(4000, json.get("code").getAsInt());
    }

    @Test
    void verifyShouldSucceedWithValidTrack() throws Exception {
        JsonObject challenge = JsonParser.parseString(
                TestHttp.signedPost(port, "/v1/challenge", "{}").body()).getAsJsonObject();
        String id = challenge.getAsJsonObject("data").get("id").getAsString();

        String cacheKey = "captcha:challenge:" + id;
        CacheStore cacheStore = imageCaptchaApplication.getCacheStore();
        AnyMap validData = cacheStore.getCache(cacheKey);
        assertNotNull(validData, "challenge 校验数据应存在缓存中");
        float percentage = validData.getFloat(SimpleImageCaptchaValidator.PERCENTAGE_KEY);

        int bgWidth = 600;
        int targetX = Math.round(percentage * bgWidth);
        long now = System.currentTimeMillis();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bgImageWidth", bgWidth);
        data.put("bgImageHeight", 360);
        data.put("templateImageWidth", 110);
        data.put("templateImageHeight", 110);
        data.put("startTime", now - 1000);
        data.put("stopTime", now);
        data.put("left", 0);
        data.put("top", 0);
        List<Map<String, Object>> tracks = new ArrayList<>();
        tracks.add(Map.of("x", 0.0, "y", 0.0, "t", 0, "type", "MOVE"));
        tracks.add(Map.of("x", (double) targetX, "y", 8.0, "t", 800, "type", "MOVE"));
        data.put("trackList", tracks);
        data.put("data", null);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", id);
        body.put("data", data);

        HttpResponse<String> response = TestHttp.signedPost(port, "/v1/verify", GSON.toJson(body));
        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals(200, response.statusCode());
        assertEquals(200, json.get("code").getAsInt());
    }

    @Test
    void verifyShouldRejectCrossTenantId() throws Exception {
        String body = "{\"id\":\"other-app_0123456789abcdef0123456789abcdef\",\"data\":{}}";
        HttpResponse<String> response = TestHttp.signedPost(port, "/v1/verify", body);
        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals(400, response.statusCode());
        assertEquals(403, json.get("code").getAsInt());
    }

    @Test
    void verifyShouldRejectTooManyTrackPoints() throws Exception {
        List<Map<String, Object>> tracks = new ArrayList<>();
        for (int i = 0; i < 2001; i++) {
            tracks.add(Map.of("x", 0.0, "y", 0.0, "t", i, "type", "MOVE"));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bgImageWidth", 600);
        data.put("trackList", tracks);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", TestHttp.DEMO_APP_ID + "_0123456789abcdef0123456789abcdef");
        body.put("data", data);
        HttpResponse<String> response = TestHttp.signedPost(port, "/v1/verify", GSON.toJson(body));
        assertEquals(400, response.statusCode());
    }

    @Test
    void shouldRejectWrongSignature() throws Exception {
        HttpResponse<String> response = TestHttp.signedPost(port, "/v1/challenge",
                TestHttp.DEMO_APP_ID, "wrong-secret-wrong-secret-wrong-secret",
                UUID.randomUUID().toString().replace("-", ""), TestHttp.nowSeconds(), "{}");
        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals(401, response.statusCode());
        assertEquals(4010, json.get("code").getAsInt());
    }

    @Test
    void shouldRejectExpiredTimestamp() throws Exception {
        HttpResponse<String> response = TestHttp.signedPost(port, "/v1/challenge",
                TestHttp.DEMO_APP_ID, TestHttp.DEMO_SECRET,
                UUID.randomUUID().toString().replace("-", ""), TestHttp.nowSeconds() - 3600, "{}");
        JsonObject json = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals(401, response.statusCode());
        assertEquals(4010, json.get("code").getAsInt());
    }

    @Test
    void shouldRejectReplayedNonce() throws Exception {
        String nonce = UUID.randomUUID().toString().replace("-", "");
        long timestamp = TestHttp.nowSeconds();
        HttpResponse<String> first = TestHttp.signedPost(port, "/v1/challenge",
                TestHttp.DEMO_APP_ID, TestHttp.DEMO_SECRET, nonce, timestamp, "{}");
        assertEquals(200, first.statusCode());
        HttpResponse<String> second = TestHttp.signedPost(port, "/v1/challenge",
                TestHttp.DEMO_APP_ID, TestHttp.DEMO_SECRET, nonce, timestamp, "{}");
        JsonObject json = JsonParser.parseString(second.body()).getAsJsonObject();
        assertEquals(401, second.statusCode());
        assertEquals(4010, json.get("code").getAsInt());
    }

    @Test
    void shouldRejectOversizedBody() throws Exception {
        String padding = "x".repeat(300_000);
        String body = "{\"type\":\"SLIDER\",\"padding\":\"" + padding + "\"}";
        HttpResponse<String> response = TestHttp.signedPost(port, "/v1/challenge", body);
        assertEquals(400, response.statusCode());
    }

    @Test
    void adminPathShouldNotBeAccessibleOnBusinessPort() throws Exception {
        HttpResponse<String> response = TestHttp.plainGet(port, "/admin/v1/apps");
        assertEquals(404, response.statusCode());
    }

    @Test
    void healthEndpointShouldBeAvailable() throws Exception {
        HttpResponse<String> response = TestHttp.plainGet(port, "/actuator/health");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("UP"));
    }

    @Test
    void shouldRejectNonJsonContentType() throws Exception {
        java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder(
                        java.net.URI.create("http://127.0.0.1:" + port + "/v1/challenge"))
                .header("Content-Type", "text/plain")
                .POST(java.net.http.HttpRequest.BodyPublishers.ofString("{}"))
                .build();
        HttpResponse<String> response = java.net.http.HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(400, response.statusCode());
    }

    @Test
    void shouldRejectGetOnApi() throws Exception {
        HttpResponse<String> response = TestHttp.plainGet(port, "/v1/challenge");
        assertEquals(405, response.statusCode());
        assertTrue(response.body().contains("403"));
    }
}
