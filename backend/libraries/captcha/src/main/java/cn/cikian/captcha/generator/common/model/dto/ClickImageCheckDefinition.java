package cn.cikian.captcha.generator.common.model.dto;

import cn.cikian.captcha.resource.common.model.dto.Resource;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.awt.*;
import java.awt.image.BufferedImage;

/**
 * <p>
 * 点击图片校验描述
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
public class ClickImageCheckDefinition {
    /** 提示. */
    private Resource tip;
    private ImgWrapper tipImage;
    /** x. */
    private Integer x;
    /** y. */
    private Integer y;
    /** 宽. */
    private Integer width;
    /** 高. */
    private Integer height;
    /** 颜色. */
    private Color imageColor;

    /**
     * <p>
     * 点击图片包装对象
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
    public static class ImgWrapper {
        /** 图片. */
        private BufferedImage image;
        /** 提示. */
        private Resource tip;
        /** 图片颜色. */
        private Color imageColor;
    }

}
