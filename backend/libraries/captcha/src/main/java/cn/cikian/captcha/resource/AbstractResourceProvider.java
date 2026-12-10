package cn.cikian.captcha.resource;

import cn.cikian.captcha.resource.common.model.dto.Resource;

import java.io.InputStream;

/**
 * <p>
 * 抽象的ResourceProvider
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public abstract class AbstractResourceProvider implements ResourceProvider {
    @Override
    public InputStream getResourceInputStream(Resource data) {
        InputStream resourceInputStream = doGetResourceInputStream(data);
        if (resourceInputStream == null) {
            throw new IllegalArgumentException("无法读到指定的资源[" + getName() + "]" + data);
        }
        return resourceInputStream;
    }

    /**
     * 通过 Resource 获取  InputStream
     *
     * @param data data
     * @return InputStream
     */
    public abstract InputStream doGetResourceInputStream(Resource data);
}
