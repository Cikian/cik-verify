package cn.cikian.captcha.server.security;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * HMAC 签名固定向量测试：用于保证 Java/Node 两端 canonical 完全一致
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
class RequestSignatureTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void shouldMatchChallengeVector() {
        byte[] body = "{\"type\":\"SLIDER\"}".getBytes(StandardCharsets.UTF_8);
        assertEquals("d711e6236fe6a9f1a89f25c090187d87cb721fd89c472455510a14021e9d55d4",
                RequestSignature.sha256Hex(body));
        String canonical = RequestSignature.canonical("POST", "/v1/challenge",
                "1792330000", "9f1c2a7b4e6d8c0a", body);
        assertEquals("POST\n/v1/challenge\n1792330000\n9f1c2a7b4e6d8c0a\n"
                + "d711e6236fe6a9f1a89f25c090187d87cb721fd89c472455510a14021e9d55d4", canonical);
        assertEquals("527c4c383f905443a94b9dcb25858e25bbfd77efa2ffb65b13f257435c913add",
                RequestSignature.hmacSha256Hex(SECRET, canonical));
    }

    @Test
    void shouldMatchVerifyVector() {
        String body = "{\"id\":\"demo-app_0123456789abcdef0123456789abcdef\","
                + "\"data\":{\"bgImageWidth\":600,\"bgImageHeight\":360,"
                + "\"templateImageWidth\":110,\"templateImageHeight\":110,"
                + "\"startTime\":1792330000000,\"stopTime\":1792330002400,\"left\":0,\"top\":0,"
                + "\"trackList\":[{\"x\":0.0,\"y\":0.0,\"t\":0,\"type\":\"MOVE\"}],\"data\":null}}";
        String canonical = RequestSignature.canonical("POST", "/v1/verify",
                "1792330001", "9f1c2a7b4e6d8c0b", body.getBytes(StandardCharsets.UTF_8));
        assertEquals("47c5d5113598c25d25133e3df9a8923eb616ed398622e5e3410a6af1437d927d",
                RequestSignature.hmacSha256Hex(SECRET, canonical));
    }

    @Test
    void shouldSortQueryStably() {
        assertEquals("a=1&b=2&b=3&c=4", RequestSignature.sortedQuery("c=4&b=2&a=1&b=3"));
    }

    @Test
    void constantTimeEqualsShouldWork() {
        assertTrue(RequestSignature.constantTimeEquals("abc", "abc"));
        assertFalse(RequestSignature.constantTimeEquals("abc", "abd"));
        assertFalse(RequestSignature.constantTimeEquals("abc", null));
        assertFalse(RequestSignature.constantTimeEquals(null, "abc"));
    }
}
