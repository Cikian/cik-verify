package cn.cikian.captcha.server.portal.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 门户密码哈希单元测试：格式、正确密码、错误密码与非法摘要
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
class PortalPasswordHasherTest {

    private final PortalPasswordHasher hasher = new PortalPasswordHasher();

    @Test
    void shouldHashInContractFormat() {
        String hash = hasher.hash("Abc12345");
        assertTrue(hash.startsWith("pbkdf2_sha256$120000$"));
        assertTrue(PortalPasswordHasher.isWellFormed(hash));
        String[] parts = hash.split("\\$");
        assertTrue(parts[2].length() > 0);
        assertTrue(parts[3].length() > 0);
    }

    @Test
    void shouldMatchCorrectPassword() {
        String hash = hasher.hash("Abc12345");
        assertTrue(hasher.matches("Abc12345", hash));
    }

    @Test
    void shouldRejectWrongPassword() {
        String hash = hasher.hash("Abc12345");
        assertFalse(hasher.matches("Abc12346", hash));
        assertFalse(hasher.matches("", hash));
        assertFalse(hasher.matches(null, hash));
    }

    @Test
    void shouldUseRandomSalt() {
        String first = hasher.hash("Abc12345");
        String second = hasher.hash("Abc12345");
        assertNotEquals(first, second);
        assertTrue(hasher.matches("Abc12345", first));
        assertTrue(hasher.matches("Abc12345", second));
    }

    @Test
    void shouldRejectMalformedHash() {
        assertFalse(PortalPasswordHasher.isWellFormed(null));
        assertFalse(PortalPasswordHasher.isWellFormed("plain-text"));
        assertFalse(PortalPasswordHasher.isWellFormed("pbkdf2_sha256$0$c2FsdA==$aGFzaA=="));
        assertFalse(PortalPasswordHasher.isWellFormed("pbkdf2_sha256$120000$not-base64$hash"));
        assertFalse(hasher.matches("Abc12345", "plain-text"));
        assertFalse(hasher.matches("Abc12345", "pbkdf2_sha256$120000$bad$bad"));
    }
}
