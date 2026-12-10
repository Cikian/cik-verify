package cn.cikian.captcha.server;

import cn.cikian.captcha.resource.impl.LocalMemoryResourceStore;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.resource.CaptchaResourceService;
import cn.cikian.captcha.server.support.TestHttp;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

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
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * <p>
 * 管理端批量上传集成测试：结果顺序、单文件失败隔离、整批只刷新一次、数量/大小限制与审计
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
class AdminBatchUploadIntegrationTest {

    private static final String TOKEN = "test-admin-token-0123456789abcdef0123456789";
    private static final int ADMIN_PORT = freePort();
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void adminProperties(DynamicPropertyRegistry registry) {
        registry.add("captcha-server.admin.port", () -> ADMIN_PORT);
        registry.add("captcha-server.admin.token", () -> TOKEN);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private LocalMemoryResourceStore resourceStore;

    @MockitoSpyBean
    private CaptchaResourceService resourceService;

    @BeforeEach
    void resetInvocations() {
        Mockito.clearInvocations(resourceService);
    }

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("DELETE FROM captcha_resource WHERE tag LIKE 'batch-test-%'");
        resourceService.reloadStore();
    }

    @Test
    void shouldBatchUploadInOrderAndIsolateFailures() throws Exception {
        String tag = "batch-test-" + uniqueSuffix();
        byte[] png = imagePng();
        List<FilePart> files = List.of(
                new FilePart("files", "a.png", "image/png", png),
                new FilePart("files", "b.gif", "image/gif", "not-an-image".getBytes(StandardCharsets.UTF_8)),
                new FilePart("files", "c.png", "image/png", png));
        HttpResponse<String> response = multipart("/admin/v1/resources/batch", files,
                "captchaType", "ALL", "storageType", "LOCAL", "tag", tag);
        assertEquals(200, response.statusCode(), response.body());
        JsonObject data = JsonParser.parseString(response.body()).getAsJsonObject()
                .getAsJsonObject("data");
        assertEquals(2, data.get("successCount").getAsInt());
        assertEquals(1, data.get("failureCount").getAsInt());
        JsonArray results = data.getAsJsonArray("results");
        assertEquals(3, results.size());

        JsonObject first = results.get(0).getAsJsonObject();
        assertEquals("a.png", first.get("fileName").getAsString());
        assertTrue(first.get("success").getAsBoolean());
        assertTrue(first.get("error").isJsonNull());
        JsonObject firstResource = first.getAsJsonObject("resource");
        assertEquals("ALL", firstResource.get("captchaType").getAsString());
        assertEquals("LOCAL", firstResource.get("storageType").getAsString());
        assertEquals(tag, firstResource.get("tag").getAsString());
        assertTrue(firstResource.get("id").getAsLong() > 0);

        JsonObject second = results.get(1).getAsJsonObject();
        assertEquals("b.gif", second.get("fileName").getAsString());
        assertFalse(second.get("success").getAsBoolean());
        assertTrue(second.get("resource").isJsonNull());
        JsonObject error = second.getAsJsonObject("error");
        assertEquals(403, error.get("code").getAsInt());
        assertFalse(error.get("msg").getAsString().isBlank());

        JsonObject third = results.get(2).getAsJsonObject();
        assertEquals("c.png", third.get("fileName").getAsString());
        assertTrue(third.get("success").getAsBoolean());

        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_resource WHERE tag = ?", Integer.class, tag));
        // ALL 资源会注入所有图片类型池，说明整批结束后资源池已刷新
        assertEquals(2, resourceStore.listResourcesByTypeAndTag("SLIDER", tag).size());
        assertEquals(2, resourceStore.listResourcesByTypeAndTag("ROTATE", tag).size());
        // 整批只刷新一次资源池
        verify(resourceService, times(1)).reloadStore();

        String detail = jdbcTemplate.queryForObject("""
                        SELECT detail FROM captcha_audit_log
                        WHERE action = 'RESOURCE_BATCH_UPLOAD' AND target = 'resources/batch'
                        ORDER BY id DESC LIMIT 1
                        """, String.class);
        assertTrue(detail.contains("2"), detail);
    }

    @Test
    void shouldRejectTooManyFiles() throws Exception {
        String tag = "batch-test-" + uniqueSuffix();
        byte[] png = imagePng();
        List<FilePart> files = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            files.add(new FilePart("files", "too-many-" + i + ".png", "image/png", png));
        }
        HttpResponse<String> response = multipart("/admin/v1/resources/batch", files,
                "captchaType", "ALL", "tag", tag);
        assertEquals(400, response.statusCode(), response.body());
        assertEquals(403, JsonParser.parseString(response.body()).getAsJsonObject()
                .get("code").getAsInt());
        assertTrue(response.body().contains("20"));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_resource WHERE tag = ?", Integer.class, tag));
    }

    @Test
    void shouldRejectEmptyAndOversizeBatch() {
        ApiException empty = assertThrows(ApiException.class,
                () -> resourceService.uploadBatch(List.of(), "ALL", "LOCAL", "batch-test-empty"));
        assertEquals(ErrorCode.INVALID_PARAM, empty.getErrorCode());

        byte[] oversized = new byte[26_214_401];
        MockMultipartFile first = new MockMultipartFile("files", "big-1.png", "image/png", oversized);
        MockMultipartFile second = new MockMultipartFile("files", "big-2.png", "image/png", oversized);
        Mockito.clearInvocations(resourceService);
        ApiException tooLarge = assertThrows(ApiException.class,
                () -> resourceService.uploadBatch(List.of(first, second), "ALL", "LOCAL",
                        "batch-test-oversize"));
        assertEquals(ErrorCode.INVALID_PARAM, tooLarge.getErrorCode());
        assertTrue(tooLarge.getMessage().contains("50MB"));
        verify(resourceService, never()).reloadStore();
    }

    @Test
    void shouldRejectBatchWithoutFiles() throws Exception {
        HttpResponse<String> response = multipart("/admin/v1/resources/batch", List.of(),
                "captchaType", "ALL");
        assertEquals(400, response.statusCode(), response.body());
    }

    @Test
    void shouldAuditSingleUploadAndResourceActions() throws Exception {
        String tag = "batch-test-" + uniqueSuffix();
        HttpResponse<String> upload = multipart("/admin/v1/resources", List.of(
                        new FilePart("file", "single.png", "image/png", imagePng())),
                "captchaType", "SLIDER", "storageType", "LOCAL", "tag", tag);
        assertEquals(200, upload.statusCode(), upload.body());
        JsonObject resource = JsonParser.parseString(upload.body()).getAsJsonObject()
                .getAsJsonObject("data");
        long id = resource.get("id").getAsLong();
        assertEquals(1, jdbcTemplate.queryForObject("""
                        SELECT COUNT(*) FROM captcha_audit_log
                        WHERE action = 'RESOURCE_UPLOAD' AND target = ?
                        """, Integer.class, String.valueOf(id)));

        assertEquals(200, TestHttp.adminPost(ADMIN_PORT,
                "/admin/v1/resources/" + id + "/disable", TOKEN).statusCode());
        assertEquals(1, jdbcTemplate.queryForObject("""
                        SELECT COUNT(*) FROM captcha_audit_log
                        WHERE action = 'RESOURCE_DISABLE' AND target = ?
                        """, Integer.class, String.valueOf(id)));

        assertEquals(200, TestHttp.adminSend(ADMIN_PORT, "DELETE",
                "/admin/v1/resources/" + id, TOKEN, null).statusCode());
        assertEquals(1, jdbcTemplate.queryForObject("""
                        SELECT COUNT(*) FROM captcha_audit_log
                        WHERE action = 'RESOURCE_DELETE' AND target = ?
                        """, Integer.class, String.valueOf(id)));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM captcha_resource WHERE id = ?", Integer.class, id));
    }

    private HttpResponse<String> multipart(String path, List<FilePart> files,
                                           String... fields) throws Exception {
        String boundary = "----captcha-batch-test-" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (int i = 0; i < fields.length; i += 2) {
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\""
                    + fields[i] + "\"\r\n\r\n" + fields[i + 1] + "\r\n")
                    .getBytes(StandardCharsets.UTF_8));
        }
        for (FilePart file : files) {
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\""
                    + file.fieldName() + "\"; filename=\""
                    + file.fileName() + "\"\r\nContent-Type: " + file.contentType() + "\r\n\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            body.write(file.bytes());
            body.write("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        body.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + ADMIN_PORT + path))
                .timeout(Duration.ofSeconds(30))
                .header("X-Admin-Token", TOKEN)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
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

    private static String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private record FilePart(String fieldName, String fileName, String contentType, byte[] bytes) {
    }
}
