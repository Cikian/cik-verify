package cn.cikian.captcha.client;

import cn.cikian.captcha.client.security.CaptchaSigner;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * <p>
 * 验证码服务客户端：负责 HMAC 签名、调用 challenge/verify、错误码透传（不重试、fail-closed）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class CaptchaClient {

    private static final Logger log = LoggerFactory.getLogger(CaptchaClient.class);
    private static final Type MAP_TYPE = new TypeToken<Map<String, Object>>() {
    }.getType();
    private static final String CHALLENGE_PATH = "/v1/challenge";
    private static final String VERIFY_PATH = "/v1/verify";

    private final CaptchaClientProperties properties;
    private final String baseUrl;
    private final HttpClient httpClient;
    private final Gson gson = new Gson();
    private final Clock clock = Clock.systemUTC();

    public CaptchaClient(CaptchaClientProperties properties) {
        properties.validate();
        this.properties = properties;
        this.baseUrl = properties.normalizedServiceUrl();
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getTimeoutMillis()))
                .build();
    }

    public ApiResult<Object> challenge(String type, String clientIp) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (type != null && !type.isBlank()) {
            body.put("type", type.trim().toUpperCase());
        }
        if (clientIp != null && !clientIp.isBlank()) {
            body.put("clientIp", clientIp.trim());
        }
        return post(CHALLENGE_PATH, body);
    }

    public ApiResult<Object> verify(String id, Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", id);
        body.put("data", data);
        return post(VERIFY_PATH, body);
    }

    @SuppressWarnings("unchecked")
    private ApiResult<Object> post(String path, Map<String, Object> body) {
        long start = System.currentTimeMillis();
        byte[] bodyBytes = gson.toJson(body).getBytes(StandardCharsets.UTF_8);
        String timestamp = Long.toString(clock.instant().getEpochSecond());
        String nonce = UUID.randomUUID().toString().replace("-", "");
        String signature = CaptchaSigner.sign(properties.getAppSecret(),
                CaptchaSigner.canonical("POST", path, timestamp, nonce, bodyBytes));
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Content-Type", "application/json")
                .header(CaptchaSigner.HEADER_APP_ID, properties.getAppId())
                .header(CaptchaSigner.HEADER_TIMESTAMP, timestamp)
                .header(CaptchaSigner.HEADER_NONCE, nonce)
                .header(CaptchaSigner.HEADER_SIGNATURE, signature)
                .POST(HttpRequest.BodyPublishers.ofByteArray(bodyBytes))
                .timeout(Duration.ofMillis(properties.getTimeoutMillis()))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            ApiResult<Object> result = parse(response.statusCode(), response.body());
            log.debug("captcha_client_call path={} httpStatus={} code={} costMs={}",
                    path, response.statusCode(), result.code(), System.currentTimeMillis() - start);
            return result;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("captcha_client_interrupted path={}", path);
            return ApiResult.error(5000, "验证码服务暂不可用");
        } catch (IOException | RuntimeException e) {
            log.warn("captcha_client_error path={} error={}", path, e.getClass().getSimpleName());
            return ApiResult.error(5000, "验证码服务暂不可用");
        }
    }

    @SuppressWarnings("unchecked")
    private ApiResult<Object> parse(int httpStatus, String body) {
        if (body != null && !body.isBlank()) {
            try {
                Map<String, Object> map = gson.fromJson(body, MAP_TYPE);
                if (map != null && map.get("code") instanceof Number number) {
                    Object msg = map.get("msg");
                    return new ApiResult<>(number.intValue(), msg == null ? "" : String.valueOf(msg),
                            map.get("data"));
                }
            } catch (RuntimeException ignored) {
                // 响应体不是预期 JSON，按 HTTP 状态映射
            }
        }
        return switch (httpStatus) {
            case 401 -> ApiResult.error(4010, "签名校验失败");
            case 403 -> ApiResult.error(4030, "应用不可用");
            case 429 -> ApiResult.error(4290, "配额超限");
            default -> ApiResult.error(5000, "验证码服务暂不可用");
        };
    }
}
