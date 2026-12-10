package cn.cikian.captcha.server.support;

import cn.cikian.captcha.server.security.RequestSignature;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

/**
 * <p>
 * 集成测试 HTTP 工具：按契约生成 HMAC 签名请求
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public final class TestHttp {

    public static final String DEMO_APP_ID = "demo-app";
    public static final String DEMO_SECRET = "dev-only-change-me-0123456789abcdef";

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private TestHttp() {
    }

    public static HttpResponse<String> signedPost(int port, String path, String appId, String secret,
                                                 String nonce, long timestamp, String body) throws Exception {
        String signature = RequestSignature.hmacSha256Hex(secret,
                RequestSignature.canonical("POST", path, Long.toString(timestamp), nonce,
                        body.getBytes(StandardCharsets.UTF_8)));
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json")
                .header(RequestSignature.HEADER_APP_ID, appId)
                .header(RequestSignature.HEADER_TIMESTAMP, Long.toString(timestamp))
                .header(RequestSignature.HEADER_NONCE, nonce)
                .header(RequestSignature.HEADER_SIGNATURE, signature)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .timeout(Duration.ofSeconds(10))
                .build();
        return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    public static HttpResponse<String> signedPost(int port, String path, String body) throws Exception {
        return signedPost(port, path, DEMO_APP_ID, DEMO_SECRET,
                UUID.randomUUID().toString().replace("-", ""), nowSeconds(), body);
    }

    public static HttpResponse<String> adminGet(int adminPort, String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + adminPort + path))
                .GET()
                .timeout(Duration.ofSeconds(10));
        if (token != null) {
            builder.header("X-Admin-Token", token);
        }
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    public static HttpResponse<String> adminPost(int adminPort, String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + adminPort + path))
                .POST(HttpRequest.BodyPublishers.noBody())
                .timeout(Duration.ofSeconds(10));
        if (token != null) {
            builder.header("X-Admin-Token", token);
        }
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    public static HttpResponse<String> adminSend(int adminPort, String method, String path,
                                                 String token, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + adminPort + path))
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .timeout(Duration.ofSeconds(10));
        if (token != null) {
            builder.header("X-Admin-Token", token);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    public static HttpResponse<String> plainGet(int port, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .GET()
                .timeout(Duration.ofSeconds(10))
                .build();
        return CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }

    public static long nowSeconds() {
        return System.currentTimeMillis() / 1000;
    }
}
