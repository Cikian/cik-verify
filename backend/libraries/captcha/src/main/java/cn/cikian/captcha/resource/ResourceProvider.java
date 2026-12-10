package cn.cikian.captcha.resource;

import cn.cikian.captcha.resource.common.model.dto.Resource;

import java.io.InputStream;

/**
 * <p>
 * 资源提供者
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface ResourceProvider {

    /**
     * 获取资源
     *
     * @param data data
     * @return InputStream
     */
    InputStream getResourceInputStream(Resource data);

    /**
     * 是否支持
     *
     * @param resource resource
     * @return boolean
     */
    boolean supported(Resource resource);

    /**
     * 放弃资源提供者名称
     *
     * @return String
     */
    String getName();
}
