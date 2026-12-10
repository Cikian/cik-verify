package cn.cikian.captcha.application;

import lombok.Getter;

/**
 * <p>
 * 验证码图片类型
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Getter
public enum CaptchaImageType {

    /** webp类型. */
    WEBP,
    /** jpg+png类型. */
    JPEG_PNG;

    public static CaptchaImageType getType(String bgImageType, String sliderImageType) {
        if ("webp".equalsIgnoreCase(bgImageType) && "webp".equalsIgnoreCase(sliderImageType)) {
            return WEBP;
        }
        if (("jpeg".equalsIgnoreCase(bgImageType) || "jpg".equalsIgnoreCase(bgImageType)) && "png".equalsIgnoreCase(sliderImageType)) {
            return JPEG_PNG;
        }
        return null;
    }
}
