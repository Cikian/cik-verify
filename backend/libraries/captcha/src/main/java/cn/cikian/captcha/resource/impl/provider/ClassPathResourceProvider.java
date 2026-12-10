package cn.cikian.captcha.resource.impl.provider;

import cn.cikian.captcha.resource.AbstractResourceProvider;
import cn.cikian.captcha.resource.common.model.dto.Resource;

import java.io.InputStream;

/**
 * <p>
 * classpath 资源提供者
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class ClassPathResourceProvider extends AbstractResourceProvider {

    public static final String NAME = "classpath";

    public static ClassLoader classLoader;

    @Override
    public InputStream doGetResourceInputStream(Resource data) {
        if (classLoader == null) {
            return getClassLoader().getResourceAsStream(data.getData());
        }
        return classLoader.getResourceAsStream(data.getData());
    }

    @Override
    public boolean supported(Resource resource) {
        return NAME.equalsIgnoreCase(resource.getType());
    }

    @Override
    public String getName() {
        return NAME;
    }

    private static ClassLoader getClassLoader() {
        ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
        if (classLoader == null) {
            classLoader = ClassPathResourceProvider.getClassLoader();
        }
        if (classLoader == null) {
            classLoader = ClassLoader.getSystemClassLoader();
        }
        return classLoader;
    }

    public static void setClassLoader(ClassLoader classLoader) {
        ClassPathResourceProvider.classLoader = classLoader;
    }
}
