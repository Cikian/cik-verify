package cn.cikian.captcha.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import cn.cikian.captcha.resource.common.model.dto.Resource;
import cn.cikian.captcha.resource.impl.LocalMemoryResourceStore;
import cn.cikian.captcha.server.resource.CaptchaResourceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 管理端资源上传/预览/删除集成测试：本地存储写入磁盘 + MySQL 记录 + 内核资源刷新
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
class AdminResourceIntegrationTest {

    private static final String TOKEN = "test-admin-token-0123456789abcdef0123456789";
    private static final int ADMIN_PORT = freePort();

    @DynamicPropertySource
    static void adminProperties(DynamicPropertyRegistry registry) {
        registry.add("captcha-server.admin.port", () -> ADMIN_PORT);
        registry.add("captcha-server.admin.token", () -> TOKEN);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private LocalMemoryResourceStore resourceStore;

    @Autowired
    private CaptchaResourceService resourceService;

    @BeforeEach
    void resetOssSuffix() {
        resourceService.updateOssThumbnailSuffix("");
    }

    @Test
    void ossSuffixSettingShouldApplyToOssPublicUrl() throws Exception {
        HttpResponse<String> initial = get("/admin/v1/resources/settings");
        assertEquals(200, initial.statusCode(), initial.body());
        assertEquals("", JsonParser.parseString(initial.body()).getAsJsonObject()
                .getAsJsonObject("data").get("ossThumbnailSuffix").getAsString());

        HttpResponse<String> saved = sendJson("PUT", "/admin/v1/resources/settings",
                "{\"ossThumbnailSuffix\":\"!default\"}");
        assertEquals(200, saved.statusCode(), saved.body());
        assertEquals("!default", JsonParser.parseString(saved.body()).getAsJsonObject()
                .getAsJsonObject("data").get("ossThumbnailSuffix").getAsString());

        jdbcTemplate.update("""
                INSERT INTO captcha_resource
                    (captcha_type, storage_type, location, public_url, object_key, tag,
                     enabled, sort_order, original_name, content_type)
                VALUES ('ALL', 'OSS', 'cdn/pic.jpg', 'https://cdn.example.com/pic.jpg',
                        'cdn/pic.jpg', 'suffix-test', 1, 0, 'pic.jpg', 'image/jpeg')
                """);
        try {
            resourceService.updateOssThumbnailSuffix("!default");
            List<Resource> resources = resourceStore.listResourcesByTypeAndTag("SLIDER", "suffix-test");
            assertTrue(resources.stream().anyMatch(resource ->
                            "https://cdn.example.com/pic.jpg!default".equals(resource.getData())),
                    "OSS publicUrl should be suffixed");
        } finally {
            jdbcTemplate.update("DELETE FROM captcha_resource WHERE tag = 'suffix-test'");
            resourceService.updateOssThumbnailSuffix("");
        }

        HttpResponse<String> invalid = sendJson("PUT", "/admin/v1/resources/settings",
                "{\"ossThumbnailSuffix\":\"default\"}");
        assertEquals(400, invalid.statusCode(), invalid.body());
    }

    @Test
    void sharedAllResourceShouldBeAvailableForEveryImageType() throws Exception {
        byte[] png = imagePng();
        HttpResponse<String> upload = multipart("/admin/v1/resources", png, "all.png",
                "storageType", "LOCAL", "tag", "test-all");
        assertEquals(200, upload.statusCode(), upload.body());
        JsonObject data = JsonParser.parseString(upload.body()).getAsJsonObject()
                .getAsJsonObject("data");
        long id = data.get("id").getAsLong();
        try {
            // 不传 captchaType 时默认落到通用池 ALL
            assertEquals("ALL", data.get("captchaType").getAsString());
            assertEquals("LOCAL", data.get("storageType").getAsString());
            assertEquals(600, data.get("width").getAsInt());
            assertEquals(360, data.get("height").getAsInt());
            for (String type : new String[]{"SLIDER", "ROTATE", "CONCAT", "WORD_IMAGE_CLICK"}) {
                assertFalse(resourceStore.listResourcesByTypeAndTag(type, "test-all").isEmpty(),
                        "ALL resource should be available for " + type);
            }
            assertTrue(resourceStore.listResourcesByTypeAndTag("ALL", "test-all").isEmpty(),
                    "ALL is a management pool, not a runtime captcha type");
        } finally {
            assertEquals(200, delete("/admin/v1/resources/" + id).statusCode());
        }
    }

    @Test
    void shouldUploadPreviewDisableAndDeleteLocalResource() throws Exception {
        byte[] png = imagePng();
        HttpResponse<String> upload = multipart("/admin/v1/resources", png, "test.png",
                "captchaType", "SLIDER", "storageType", "LOCAL", "tag", "test-upload");
        assertEquals(200, upload.statusCode(), upload.body());
        JsonObject data = JsonParser.parseString(upload.body()).getAsJsonObject()
                .getAsJsonObject("data");
        long id = data.get("id").getAsLong();
        assertEquals("LOCAL", data.get("storageType").getAsString());
        assertEquals("SLIDER", data.get("captchaType").getAsString());
        assertEquals(600, data.get("width").getAsInt());
        assertEquals(360, data.get("height").getAsInt());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_resource WHERE id = ? AND tag = 'test-upload'",
                Integer.class, id));

        HttpResponse<String> content = get("/admin/v1/resources/" + id + "/content");
        assertEquals(200, content.statusCode());
        assertTrue(content.headers().firstValue("Content-Type").orElse("").startsWith("image/png"));

        HttpResponse<String> disable = post("/admin/v1/resources/" + id + "/disable");
        assertEquals(200, disable.statusCode());
        assertFalse(JsonParser.parseString(disable.body()).getAsJsonObject()
                .getAsJsonObject("data").get("enabled").getAsBoolean());

        HttpResponse<String> delete = delete("/admin/v1/resources/" + id);
        assertEquals(200, delete.statusCode());
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_resource WHERE id = ?", Integer.class, id));
    }

    private HttpResponse<String> multipart(String path, byte[] bytes, String filename,
                                           String... fields) throws Exception {
        String boundary = "----captcha-test-" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (int i = 0; i < fields.length; i += 2) {
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\""
                    + fields[i] + "\"\r\n\r\n" + fields[i + 1] + "\r\n")
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
                + filename + "\"\r\nContent-Type: image/png\r\n\r\n")
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        body.write(bytes);
        body.write("\r\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        body.write(("--" + boundary + "--\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(URI.create(base() + path))
                .timeout(Duration.ofSeconds(15))
                .header("X-Admin-Token", TOKEN)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path) throws Exception {
        return send("GET", path);
    }

    private HttpResponse<String> post(String path) throws Exception {
        return send("POST", path);
    }

    private HttpResponse<String> delete(String path) throws Exception {
        return send("DELETE", path);
    }

    private HttpResponse<String> send(String method, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base() + path))
                .timeout(Duration.ofSeconds(10))
                .header("X-Admin-Token", TOKEN)
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> sendJson(String method, String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(base() + path))
                .timeout(Duration.ofSeconds(10))
                .header("X-Admin-Token", TOKEN)
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private String base() {
        return "http://127.0.0.1:" + ADMIN_PORT;
    }

    private byte[] imagePng() throws IOException {
        BufferedImage image = new BufferedImage(600, 360, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(new Color(245, 241, 232));
        graphics.fillRect(0, 0, 600, 360);
        graphics.setColor(new Color(200, 180, 140));
        graphics.fillOval(80, 60, 180, 180);
        graphics.dispose();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
