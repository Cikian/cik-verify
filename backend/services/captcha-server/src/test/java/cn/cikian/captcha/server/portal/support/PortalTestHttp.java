package cn.cikian.captcha.server.portal.support;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

/**
 * <p>
 * 门户集成测试 HTTP 工具：Cookie 会话、JSON 解析与 Set-Cookie 断言辅助
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class PortalTestHttp {

    public static final String COOKIE_NAME = "ck_portal_session";
    public static final String DEFAULT_UA = "portal-integration-test-agent/1.0";

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private PortalTestHttp() {
    }

    public static HttpResponse<String> get(int port, String path) throws Exception {
        return get(port, path, null);
    }

    public static HttpResponse<String> get(int port, String path, String cookie) throws Exception {
        return get(port, path, cookie, DEFAULT_UA);
    }

    public static HttpResponse<String> get(int port, String path, String cookie, String userAgent)
            throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .GET()
                .header("User-Agent", userAgent)
                .timeout(Duration.ofSeconds(15));
        addCookie(builder, cookie);
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    public static HttpResponse<String> send(int port, String method, String path, String cookie,
                                            String body) throws Exception {
        return send(port, method, path, cookie, body, DEFAULT_UA);
    }

    public static HttpResponse<String> send(int port, String method, String path, String cookie,
                                            String body, String userAgent) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .header("User-Agent", userAgent)
                .timeout(Duration.ofSeconds(15));
        if (body != null) {
            builder.header("Content-Type", "application/json");
        }
        addCookie(builder, cookie);
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    public static JsonObject json(HttpResponse<String> response) {
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    public static int code(HttpResponse<String> response) {
        return json(response).get("code").getAsInt();
    }

    public static JsonObject data(HttpResponse<String> response) {
        JsonElement data = json(response).get("data");
        return data != null && data.isJsonObject() ? data.getAsJsonObject() : null;
    }

    /**
     * data 为布尔值的接口（登出/删除/改密等）
     */
    public static boolean booleanData(HttpResponse<String> response) {
        return json(response).get("data").getAsBoolean();
    }

    /**
     * 提取门户会话 Cookie（name=value），不存在返回 null
     */
    public static String sessionCookie(HttpResponse<String> response) {
        return setCookieHeader(response)
                .map(value -> {
                    int semicolon = value.indexOf(';');
                    return semicolon < 0 ? value : value.substring(0, semicolon);
                })
                .orElse(null);
    }

    public static Optional<String> setCookieHeader(HttpResponse<String> response) {
        return response.headers().allValues("Set-Cookie").stream()
                .filter(value -> value.startsWith(COOKIE_NAME + "="))
                .findFirst();
    }

    public static String header(HttpResponse<String> response, String name) {
        return response.headers().firstValue(name).orElse("");
    }

    private static void addCookie(HttpRequest.Builder builder, String cookie) {
        if (cookie != null && !cookie.isBlank()) {
            builder.header("Cookie", cookie);
        }
    }
}
