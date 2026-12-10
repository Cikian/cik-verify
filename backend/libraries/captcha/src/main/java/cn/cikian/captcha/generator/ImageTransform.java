package cn.cikian.captcha.generator;

import cn.cikian.captcha.generator.common.model.dto.CustomData;
import cn.cikian.captcha.generator.common.model.dto.GenerateParam;
import cn.cikian.captcha.generator.common.model.dto.ImageTransformData;
import cn.cikian.captcha.resource.common.model.dto.Resource;

import java.awt.image.BufferedImage;

/**
 * <p>
 * 图片转换接口，可将图片转换为 Base64 等格式
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface ImageTransform {

    /**
     * 转换
     *
     * @param backgroundImage    背景图片
     * @param param              参数
     * @param backgroundResource 背景资源对象
     * @param data               自定义透传数据
     * @return ImageTransformData
     */
    default ImageTransformData transform(GenerateParam param, BufferedImage backgroundImage, Resource backgroundResource, CustomData data) {
        return transform(param, backgroundImage, null, backgroundResource, null, data);
    }

    /**
     * 转换
     *
     * @param backgroundImage    背景图片
     * @param templateImage      模板图片(可能为空)
     * @param param              参数
     * @param backgroundResource 背景资源对象
     * @param templateResource   模板资源对象(可能为空)
     * @param data               自定义透传数据
     * @return String
     */
    ImageTransformData transform(GenerateParam param,
                                 BufferedImage backgroundImage,
                                 BufferedImage templateImage,
                                 Object backgroundResource,
                                 Object templateResource,
                                 CustomData data);
}
