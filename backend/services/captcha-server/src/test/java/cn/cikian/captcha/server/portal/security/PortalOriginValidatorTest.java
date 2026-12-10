package cn.cikian.captcha.server.portal.security;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.portal.config.PortalProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 门户 Origin（CSRF）校验单元测试
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
class PortalOriginValidatorTest {

    private static PortalProperties properties(boolean enabled, String allowedOrigins,
                                               String publicBaseUrl) {
        PortalProperties properties = new PortalProperties();
        properties.setOriginCheck(enabled);
        properties.setAllowedOrigins(allowedOrigins);
        properties.setPublicBaseUrl(publicBaseUrl);
        return properties;
    }

    @Test
    void shouldSkipSafeMethodsAndDisabledCheck() {
        PortalOriginValidator validator = new PortalOriginValidator(
                properties(true, "https://portal.example.com", "https://portal.example.com"));
        assertDoesNotThrow(() -> validator.validate("GET", null));
        assertDoesNotThrow(() -> validator.validate("HEAD", null));

        PortalOriginValidator disabled = new PortalOriginValidator(
                properties(false, "", "https://portal.example.com"));
        assertDoesNotThrow(() -> disabled.validate("POST", null));
        assertDoesNotThrow(() -> disabled.validate("POST", "https://evil.example.com"));
    }

    @Test
    void shouldAcceptConfiguredOrigins() {
        PortalOriginValidator validator = new PortalOriginValidator(properties(true,
                "https://portal.example.com, http://localhost:5175/", "https://portal.example.com"));
        assertDoesNotThrow(() -> validator.validate("POST", "https://portal.example.com"));
        assertDoesNotThrow(() -> validator.validate("PUT", "http://localhost:5175"));
        assertTrue(validator.getAllowedOrigins().contains("https://portal.example.com"));
        assertTrue(validator.getAllowedOrigins().contains("http://localhost:5175"));
    }

    @Test
    void shouldFallbackToPublicBaseUrlOrigin() {
        PortalOriginValidator validator = new PortalOriginValidator(
                properties(true, "", "https://portal.example.com/console"));
        assertEquals(1, validator.getAllowedOrigins().size());
        assertDoesNotThrow(() -> validator.validate("POST", "https://portal.example.com"));
    }

    @Test
    void shouldRejectMissingOrForeignOrigin() {
        PortalOriginValidator validator = new PortalOriginValidator(
                properties(true, "https://portal.example.com", "https://portal.example.com"));

        ApiException missing = assertThrows(ApiException.class,
                () -> validator.validate("POST", null));
        assertEquals(ErrorCode.INVALID_PARAM.getCode(), missing.getErrorCode().getCode());

        ApiException blank = assertThrows(ApiException.class,
                () -> validator.validate("DELETE", "   "));
        assertEquals(ErrorCode.INVALID_PARAM.getCode(), blank.getErrorCode().getCode());

        ApiException foreign = assertThrows(ApiException.class,
                () -> validator.validate("POST", "https://evil.example.com"));
        assertEquals(ErrorCode.INVALID_PARAM.getCode(), foreign.getErrorCode().getCode());

        assertThrows(ApiException.class, () -> validator.validate("POST", "null"));
        assertThrows(ApiException.class, () -> validator.validate("POST", "ftp://portal.example.com"));
    }
}
