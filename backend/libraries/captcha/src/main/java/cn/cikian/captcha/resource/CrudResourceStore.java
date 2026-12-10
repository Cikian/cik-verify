package cn.cikian.captcha.resource;

import cn.cikian.captcha.resource.common.model.dto.Resource;
import cn.cikian.captcha.resource.common.model.dto.ResourceMap;

import java.util.List;

/**
 * <p>
 * 具有CRUD属性的资源存储器
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface CrudResourceStore extends ResourceStore {
    /**
     * 添加资源
     *
     * @param type     验证码类型
     * @param resource 资源
     */
    void addResource(String type, Resource resource);


    /**
     * 添加模板
     *
     * @param type     验证码类型
     * @param template 模板
     */
    void addTemplate(String type, ResourceMap template);

    /**
     * 删除资源
     *
     * @param type 验证码类型
     * @param id   资源ID
     * @return Resource
     */
    Resource deleteResource(String type, String id);

    /**
     * 删除模板
     *
     * @param type 验证码类型
     * @param id   资源ID
     * @return ResourceMap
     */
    ResourceMap deleteTemplate(String type, String id);

    /**
     * 获取某个资源列表
     *
     * @param type 验证码类型
     * @param tag  资源标签(可为空)
     * @return List<Resource>
     */
    List<Resource> listResourcesByTypeAndTag(String type, String tag);

    /**
     * 获取某个模板列表
     *
     * @param type 验证码类型
     * @param tag  资源标签(可为空)
     * @return List<ResourceMap>
     */
    List<ResourceMap> listTemplatesByTypeAndTag(String type, String tag);


    /**
     * 清除所有内置模板
     */
    void clearAllTemplates();

    /**
     * 清除所有内置资源
     */
    void clearAllResources();
}
