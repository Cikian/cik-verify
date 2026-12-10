package cn.cikian.captcha.server.security;

import jakarta.servlet.http.HttpServletRequest;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * <p>
 * HMAC-SHA256 请求签名：canonical 拼接、SHA256、常量时间比较
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public final class RequestSignature {

    public static final String HEADER_APP_ID = "X-Captcha-App-Id";
    public static final String HEADER_TIMESTAMP = "X-Captcha-Timestamp";
    public static final String HEADER_NONCE = "X-Captcha-Nonce";
    public static final String HEADER_SIGNATURE = "X-Captcha-Signature";

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private RequestSignature() {
    }

    public static String canonical(String method, String pathWithSortedQuery, String timestamp,
                                   String nonce, byte[] body) {
        String bodyHash = sha256Hex(body);
        return method.toUpperCase() + "\n"
                + pathWithSortedQuery + "\n"
                + timestamp + "\n"
                + nonce + "\n"
                + bodyHash;
    }

    public static String pathWithSortedQuery(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path == null || path.isEmpty()) {
            path = "/";
        }
        String query = request.getQueryString();
        if (query == null || query.isEmpty()) {
            return path;
        }
        return path + "?" + sortedQuery(query);
    }

    public static String sortedQuery(String rawQuery) {
        String[] segments = rawQuery.split("&");
        List<String> values = new ArrayList<>(segments.length);
        for (String segment : segments) {
            if (segment != null && !segment.isEmpty()) {
                values.add(segment);
            }
        }
        // 稳定排序，保证同名参数保持原始顺序
        values.sort(Comparator.comparing(RequestSignature::queryKey));
        return String.join("&", values);
    }

    private static String queryKey(String segment) {
        int index = segment.indexOf('=');
        return index < 0 ? segment : segment.substring(0, index);
    }

    public static String sha256Hex(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return toHex(digest.digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    public static String sha256Hex(String data) {
        return sha256Hex(data.getBytes(StandardCharsets.UTF_8));
    }

    public static String hmacSha256Hex(String secret, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return toHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 计算失败", e);
        }
    }

    /**
     * 常量时间比较：先各自 SHA-256 再比较，避免长度差异泄露信息
     */
    public static boolean constantTimeEquals(String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        byte[] left = expected.getBytes(StandardCharsets.UTF_8);
        byte[] right = actual.getBytes(StandardCharsets.UTF_8);
        byte[] leftHash = sha256Bytes(left);
        byte[] rightHash = sha256Bytes(right);
        return MessageDigest.isEqual(leftHash, rightHash);
    }

    private static byte[] sha256Bytes(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private static String toHex(byte[] bytes) {
        char[] chars = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int value = bytes[i] & 0xFF;
            chars[i * 2] = HEX[value >>> 4];
            chars[i * 2 + 1] = HEX[value & 0x0F];
        }
        return new String(chars);
    }
}
