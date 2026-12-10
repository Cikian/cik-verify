package cn.cikian.captcha.demo;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 演示项目端到端自测：用一个本地桩服务模拟 captcha-server 的 {@code /v1/challenge}、
 * {@code /v1/verify}，走通“静态页面 → SDK 代理 → 签发 ticket → 业务接口一次性消费”的完整链路。
 * </p>
 *
 * <p>
 * 这里桩掉验证码服务是为了让测试可离线、可重复执行；真实滑块判题由 captcha-server 负责，
 * 演示项目的职责是：页面能加载 tac、challenge/verify 代理可用、ticket 只允许消费一次。
 * </p>
 *
 * @author Cikian
 * @since 2026/10/19
 */
class CaptchaDemoFlowTest {

    private static final String USER_AGENT = "captcha-demo-test/1.0";
    private static final String CHALLENGE_JSON = """
            {"code":200,"msg":"OK","data":{"id":"demo-app_test","type":"SLIDER",
             "backgroundImage":"data:image/jpeg;base64,AAAA","templateImage":"data:image/png;base64,AAAA",
             "backgroundImageWidth":600,"backgroundImageHeight":360,
             "templateImageWidth":110,"templateImageHeight":110,"data":null}}
            """;
    private static final String VERIFY_JSON = "{\"code\":200,\"msg\":\"OK\",\"data\":null}";

    private static HttpServer stubServer;
    private static ConfigurableApplicationContext application;
    private static HttpClient httpClient;
    private static String baseUrl;

    @BeforeAll
    static void setUp() throws IOException {
        stubServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stubServer.createContext("/v1/challenge", exchange -> respond(exchange, CHALLENGE_JSON));
        stubServer.createContext("/v1/verify", exchange -> respond(exchange, VERIFY_JSON));
        stubServer.start();

        httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        application = new SpringApplication(CaptchaDemoApplication.class).run(
                "--server.port=0",
                "--ck.captcha.service-url=http://127.0.0.1:" + stubServer.getAddress().getPort(),
                "--logging.level.root=warn");

        String port = application.getEnvironment().getProperty("local.server.port");
        assertNotNull(port, "应用未暴露 local.server.port");
        baseUrl = "http://127.0.0.1:" + port;
    }

    @AfterAll
    static void tearDown() {
        if (application != null) {
            application.close();
        }
        if (stubServer != null) {
            stubServer.stop(0);
        }
    }

    @Test
    void fullFlow() throws Exception {
        // 1. 静态首页与 tac 资源可访问
        HttpResponse<String> page = send("GET", "/", null);
        assertEquals(200, page.statusCode(), "首页应返回 200");
        assertTrue(page.body().contains("发送验证码"), "首页应包含“发送验证码”按钮");
        assertTrue(page.body().contains("./tac/js/tac.js"), "首页应引用本地 tac 脚本");

        assertEquals(200, send("GET", "/tac/js/tac.js", null).statusCode(), "tac.js 应可访问");
        assertEquals(200, send("GET", "/tac/css/tac.css", null).statusCode(), "tac.css 应可访问");

        // 2. challenge 代理透传验证码服务响应
        JsonObject challenge = parse(send("POST", "/api/captcha/challenge", "{}"));
        assertEquals(200, challenge.get("code").getAsInt(), "challenge 应成功");
        String challengeId = challenge.getAsJsonObject("data").get("id").getAsString();
        assertTrue(challengeId.startsWith("demo-app_"), "challenge id 应由服务端签发");

        // 3. verify 成功后由 SDK 签发一次性 ticket
        JsonObject verify = parse(send("POST", "/api/captcha/verify", """
                {"id":"demo-app_test","data":{"bgImageWidth":600,"bgImageHeight":360,
                 "templateImageWidth":110,"templateImageHeight":110,
                 "startTime":1,"stopTime":1200,
                 "trackList":[{"x":1,"y":1,"t":1,"type":"MOVE"}]}}
                """));
        assertEquals(200, verify.get("code").getAsInt(), "verify 应成功");
        String ticket = verify.getAsJsonObject("data").get("ticket").getAsString();
        assertEquals(43, ticket.length(), "ticket 应为 32 字节的 base64url 字符串");

        // 4. 业务接口一次性消费 ticket
        JsonObject first = parse(send("POST", "/api/demo/send-code",
                "{\"ticket\":\"" + ticket + "\"}"));
        assertEquals(200, first.get("code").getAsInt(), "首次消费应成功");
        assertTrue(first.get("msg").getAsString().contains("验证通过"), "首次消费应返回成功文案");

        // 5. 同一个 ticket 重复提交必须被拒绝
        JsonObject replay = parse(send("POST", "/api/demo/send-code",
                "{\"ticket\":\"" + ticket + "\"}"));
        assertEquals(4000, replay.get("code").getAsInt(), "重复使用 ticket 应返回 4000");
        assertEquals("ticket 无效或已使用", replay.get("msg").getAsString());

        // 6. 缺失 ticket 同样 fail-closed
        JsonObject missing = parse(send("POST", "/api/demo/send-code", "{}"));
        assertEquals(4000, missing.get("code").getAsInt(), "缺失 ticket 应返回 4000");
    }

    private static void respond(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static HttpResponse<String> send(String method, String path, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", USER_AGENT);
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/json;charset=UTF-8")
                    .method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        }
        return httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static JsonObject parse(HttpResponse<String> response) {
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }
}
