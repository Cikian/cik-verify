package cn.cikian.captcha.resource;

import cn.cikian.captcha.resource.common.model.dto.Resource;
import cn.cikian.captcha.resource.common.model.dto.ResourceMap;

import java.util.List;

/**
 * <p>
 * 资源存储
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface ResourceStore {

    void init(ImageCaptchaResourceManager resourceManager);

    /**
     * 随机获取某个资源
     *
     * @param type type
     * @return Resource
     */
    List<Resource> randomGetResourceByTypeAndTag(String type, String tag, Integer quantity);

    /**
     * 随机获取某个模板通过type
     *
     * @param type type
     * @return Map<String, Resource>
     */
    List<ResourceMap> randomGetTemplateByTypeAndTag(String type, String tag,Integer quantity);

    default ResourceStore getTarget() {
        return this;
    }
}
