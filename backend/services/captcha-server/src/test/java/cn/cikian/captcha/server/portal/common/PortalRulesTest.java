package cn.cikian.captcha.server.portal.common;

import cn.cikian.captcha.common.constant.CaptchaTypeConstant;
import cn.cikian.captcha.server.common.ApiException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * <p>
 * 门户入参规则与套餐类型策略单元测试（密码/邮箱/应用名称/类型顺序与默认类型）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
class PortalRulesTest {

    @Test
    void shouldNormalizeEmail() {
        assertEquals("user@example.com", PortalValidators.requireEmail("  User@Example.COM "));
        assertThrows(ApiException.class, () -> PortalValidators.requireEmail(null));
        assertThrows(ApiException.class, () -> PortalValidators.requireEmail("not-an-email"));
        assertThrows(ApiException.class, () -> PortalValidators.requireEmail("a@b"));
        assertThrows(ApiException.class, () -> PortalValidators.requireEmail("a".repeat(190) + "@example.com"));
    }

    @Test
    void shouldValidatePasswordPolicy() {
        PortalValidators.validatePassword("Abc12345");
        PortalValidators.validatePassword("1234abcd");
        assertThrows(ApiException.class, () -> PortalValidators.validatePassword("short1"));
        assertThrows(ApiException.class, () -> PortalValidators.validatePassword("onlyletters"));
        assertThrows(ApiException.class, () -> PortalValidators.validatePassword("12345678"));
        assertThrows(ApiException.class, () -> PortalValidators.validatePassword("A1" + "x".repeat(63)));
    }

    @Test
    void shouldValidateAppName() {
        assertEquals("我的商城", PortalValidators.requireAppName("  我的商城  ", 40));
        assertEquals("Shop - 1.0_test", PortalValidators.requireAppName("Shop - 1.0_test", 40));
        assertThrows(ApiException.class, () -> PortalValidators.requireAppName("", 40));
        assertThrows(ApiException.class, () -> PortalValidators.requireAppName("name@tag", 40));
        assertThrows(ApiException.class, () -> PortalValidators.requireAppName("名".repeat(41), 40));
        assertThrows(ApiException.class, () -> PortalValidators.requireAppName(null, 40));
    }

    @Test
    void shouldOrderTypesAndPickDefaultTypeByPlan() {
        assertEquals(List.of(CaptchaTypeConstant.SLIDER, CaptchaTypeConstant.ROTATE),
                PortalCaptchaTypes.canonicalOrder(Set.of(CaptchaTypeConstant.ROTATE, CaptchaTypeConstant.SLIDER)));
        assertEquals(List.of(CaptchaTypeConstant.SLIDER, CaptchaTypeConstant.ROTATE,
                        CaptchaTypeConstant.CONCAT, CaptchaTypeConstant.WORD_IMAGE_CLICK,
                        CaptchaTypeConstant.POW),
                PortalCaptchaTypes.canonicalOrder(Set.of(CaptchaTypeConstant.POW,
                        CaptchaTypeConstant.CONCAT, CaptchaTypeConstant.ROTATE,
                        CaptchaTypeConstant.WORD_IMAGE_CLICK, CaptchaTypeConstant.SLIDER)));
        assertEquals(CaptchaTypeConstant.SLIDER,
                PortalCaptchaTypes.defaultType(Set.of(CaptchaTypeConstant.ROTATE, CaptchaTypeConstant.SLIDER)));
        assertEquals(CaptchaTypeConstant.ROTATE,
                PortalCaptchaTypes.defaultType(Set.of(CaptchaTypeConstant.ROTATE, CaptchaTypeConstant.POW)));
        assertEquals(CaptchaTypeConstant.SLIDER, PortalCaptchaTypes.defaultType(Set.of()));
        assertTrue(PortalCaptchaTypes.all().size() >= 5);
    }

    @Test
    void shouldValidateSixDigitCode() {
        assertTrue(PortalValidators.isSixDigitCode("000000"));
        assertTrue(!PortalValidators.isSixDigitCode("12345"));
        assertTrue(!PortalValidators.isSixDigitCode("1234567"));
        assertTrue(!PortalValidators.isSixDigitCode("abcdef"));
        assertTrue(!PortalValidators.isSixDigitCode(null));
    }
}
