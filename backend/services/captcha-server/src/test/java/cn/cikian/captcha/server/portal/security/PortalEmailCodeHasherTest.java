package cn.cikian.captcha.server.portal.security;

import cn.cikian.captcha.server.portal.common.PortalValidators;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 邮箱验证码生成与摘要单元测试
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
class PortalEmailCodeHasherTest {

    private static final String SECRET = "unit-test-email-code-secret-0123456789";
    private final SecureRandom random = new SecureRandom();

    @Test
    void shouldGenerateSixDigitCode() {
        for (int i = 0; i < 200; i++) {
            String code = PortalEmailCodeHasher.generateCode(random);
            assertEquals(6, code.length());
            assertTrue(code.matches("^[0-9]{6}$"));
            assertTrue(PortalValidators.isSixDigitCode(code));
        }
    }

    @Test
    void shouldHashDeterministically() {
        String first = PortalEmailCodeHasher.hash(SECRET, "user@example.com", "REGISTER", "123456");
        String second = PortalEmailCodeHasher.hash(SECRET, "user@example.com", "REGISTER", "123456");
        assertEquals(first, second);
        assertEquals(64, first.length());
    }

    @Test
    void shouldDifferByEmailPurposeAndCode() {
        String base = PortalEmailCodeHasher.hash(SECRET, "user@example.com", "REGISTER", "123456");
        assertNotEquals(base, PortalEmailCodeHasher.hash(SECRET, "other@example.com", "REGISTER", "123456"));
        assertNotEquals(base, PortalEmailCodeHasher.hash(SECRET, "user@example.com", "RESET_PASSWORD", "123456"));
        assertNotEquals(base, PortalEmailCodeHasher.hash(SECRET, "user@example.com", "REGISTER", "654321"));
        assertNotEquals(base, PortalEmailCodeHasher.hash("another-secret-0123456789abcdef", "user@example.com", "REGISTER", "123456"));
    }

    @Test
    void shouldMatchOnlyExactCode() {
        String hash = PortalEmailCodeHasher.hash(SECRET, "user@example.com", "REGISTER", "123456");
        assertTrue(PortalEmailCodeHasher.matches(SECRET, "user@example.com", "REGISTER", "123456", hash));
        assertFalse(PortalEmailCodeHasher.matches(SECRET, "user@example.com", "REGISTER", "123457", hash));
        assertFalse(PortalEmailCodeHasher.matches(SECRET, "other@example.com", "REGISTER", "123456", hash));
        assertFalse(PortalEmailCodeHasher.matches(SECRET, "user@example.com", "RESET_PASSWORD", "123456", hash));
    }

    @Test
    void shouldRejectBlankSecret() {
        assertThrows(IllegalStateException.class,
                () -> PortalEmailCodeHasher.hash("", "user@example.com", "REGISTER", "123456"));
        assertThrows(IllegalStateException.class,
                () -> PortalEmailCodeHasher.hash(null, "user@example.com", "REGISTER", "123456"));
    }
}
