package cn.cikian.captcha.generator.common.model.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * <p>
 * 图片转换成url后的对象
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
public class ImageTransformData {
    /** 背景图. */
    private String backgroundImageUrl;
    /** 模板图. */
    private String templateImageUrl;
    /** 留一个扩展数据. */
    private Object data;

    public ImageTransformData(String backgroundImageUrl, String templateImageUrl) {
        this.backgroundImageUrl = backgroundImageUrl;
        this.templateImageUrl = templateImageUrl;
    }
}
