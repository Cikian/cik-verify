package cn.cikian.captcha.generator.common;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.awt.*;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * <p>
 * 字体包装对象，用于文字点选验证码
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FontWrapper {
    //    private Font font;
//    private Float currentFontTopCoef;

    private Map<Float, Font> fontCache = new ConcurrentHashMap<>(4);
    private Font baseFont;
    public static final int DEFAULT_FONT_SIZE = 70;


    public Font getFont() {
        return getFont(DEFAULT_FONT_SIZE);
    }

    public Font getFont(float size) {
        return fontCache.computeIfAbsent(size, k -> baseFont.deriveFont(Font.BOLD, size));
    }

    public FontWrapper(Font font) {
        this.baseFont = font;
    }

    public float getFontTopCoef(Font font) {
        return 0.14645833f * font.getSize() + 0.39583333f;
    }
}
