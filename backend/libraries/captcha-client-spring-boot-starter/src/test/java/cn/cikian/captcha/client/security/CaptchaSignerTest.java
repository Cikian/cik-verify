package cn.cikian.captcha.client.security;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * <p>
 * SDK 签名固定向量：与 docs/hmac-test-vectors 及 Node SDK 保持一致
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
class CaptchaSignerTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef";

    @Test
    void shouldMatchChallengeVector() {
        byte[] body = "{\"type\":\"SLIDER\"}".getBytes(StandardCharsets.UTF_8);
        assertEquals("d711e6236fe6a9f1a89f25c090187d87cb721fd89c472455510a14021e9d55d4",
                CaptchaSigner.sha256Hex(body));
        String canonical = CaptchaSigner.canonical("POST", "/v1/challenge",
                "1792330000", "9f1c2a7b4e6d8c0a", body);
        assertEquals("527c4c383f905443a94b9dcb25858e25bbfd77efa2ffb65b13f257435c913add",
                CaptchaSigner.sign(SECRET, canonical));
    }
}
