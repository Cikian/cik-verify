package cn.cikian.captcha.application;

import cn.cikian.captcha.cache.CacheStore;
import cn.cikian.captcha.cache.StoreCacheKeyPrefix;
import cn.cikian.captcha.cache.impl.LocalCacheStore;
import cn.cikian.captcha.common.util.CollectionUtils;
import cn.cikian.captcha.generator.ImageCaptchaGenerator;
import cn.cikian.captcha.generator.ImageTransform;
import cn.cikian.captcha.generator.impl.MultiImageCaptchaGenerator;
import cn.cikian.captcha.interceptor.CaptchaInterceptor;
import cn.cikian.captcha.interceptor.EmptyCaptchaInterceptor;
import cn.cikian.captcha.resource.*;
import cn.cikian.captcha.resource.common.model.dto.Resource;
import cn.cikian.captcha.resource.common.model.dto.ResourceMap;
import cn.cikian.captcha.resource.impl.DefaultImageCaptchaResourceManager;
import cn.cikian.captcha.resource.impl.LocalMemoryResourceStore;
import cn.cikian.captcha.validator.ImageCaptchaValidator;
import cn.cikian.captcha.validator.impl.SimpleImageCaptchaValidator;

import java.util.*;

/**
 * <p>
 * 构建 ImageCaptchaApplication 的工具类
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class TACBuilder {

    private CacheStore cacheStore;
    private ImageCaptchaGenerator generator;
    private ImageCaptchaValidator validator;
    private CaptchaInterceptor interceptor = EmptyCaptchaInterceptor.INSTANCE;
    private ImageCaptchaProperties prop = new ImageCaptchaProperties();
    private ResourceStore resourceStore;
    private ImageTransform imageTransform;
    //    private List<FontWrapper> fontWrappers = new ArrayList<>();
    private Map<String, List<Resource>> resourceCache = new HashMap<>(8);
    private Map<String, List<ResourceMap>> templateCache = new HashMap<>(8);

    private String defaultTemplatePrefix = null;
    public static TACBuilder builder() {
        return new TACBuilder();
    }


    private TACBuilder() {
    }

    public TACBuilder setResourceStore(ResourceStore resourceStore) {
        this.resourceStore = resourceStore;
        return this;
    }

    public TACBuilder addDefaultTemplate(String defaultPathPrefix) {
        this.defaultTemplatePrefix = defaultPathPrefix;
        return this;
    }

    public TACBuilder addDefaultTemplate() {
        return addDefaultTemplate(DefaultBuiltInResources.PATH_PREFIX);
    }

    public TACBuilder setCacheStore(CacheStore cacheStore) {
        this.cacheStore = cacheStore;
        return this;
    }

    public TACBuilder setGenerator(ImageCaptchaGenerator generator) {
        this.generator = generator;
        return this;
    }

    public TACBuilder setValidator(ImageCaptchaValidator validator) {
        this.validator = validator;
        return this;
    }

    public TACBuilder setInterceptor(CaptchaInterceptor interceptor) {
        this.interceptor = interceptor;
        return this;
    }

    public TACBuilder addFont(Resource resource) {
        this.addResource(FontCache.FONT_TYPE, resource);
        return this;
    }


    public TACBuilder cached(int size, int waitTime, int period, Long expireTime) {
        cached(size, waitTime, period, expireTime, null);
        return this;
    }

    public TACBuilder cached(int size, int waitTime, int period, Long expireTime, Set<String> ignoredCacheFields) {
        prop.setLocalCacheEnabled(true);
        prop.setLocalCacheSize(size);
        prop.setLocalCacheWaitTime(waitTime);
        prop.setLocalCachePeriod(period);
        prop.setLocalCacheExpireTime(expireTime);
        prop.setLocalCacheIgnoredCacheFields(ignoredCacheFields);
        return this;
    }

    public TACBuilder prefix(String prefix) {
        this.prop.setPrefix(prefix);
        return this;
    }

    public TACBuilder expire(String captchaType, Long expireTime) {
        prop.getExpire().put(captchaType, expireTime);
        return this;
    }

    public TACBuilder setProp(ImageCaptchaProperties prop) {
        this.prop = prop;
        return this;
    }

//    public TACBuilder setResourceStore(ResourceStore resourceStore) {
//        this.resourceStore = resourceStore;
//        return this;
//    }


    public TACBuilder addResource(String captchaType, Resource imageResource) {
//        if (resourceStore instanceof CrudResourceStore) {
//            ((CrudResourceStore) resourceStore).addResource(captchaType, imageResource);
//        }
        cacheResource(captchaType, imageResource);
        return this;
    }

    public TACBuilder addTemplate(String captchaType, ResourceMap resourceMap) {
//        if (resourceStore instanceof CrudResourceStore) {
//            ((CrudResourceStore) resourceStore).addTemplate(captchaType, resourceMap);
//        }
        cacheTemplate(captchaType, resourceMap);
        return this;
    }

    public TACBuilder setTransform(ImageTransform imageTransform) {
        this.imageTransform = imageTransform;
        return this;
    }

    public ImageCaptchaApplication build() {
        if (cacheStore == null) {
            cacheStore = new LocalCacheStore();
        }
        if (resourceStore == null) {
            resourceStore = new LocalMemoryResourceStore();
        }
        if (resourceStore instanceof CrudResourceStore) {
            CrudResourceStore crudResourceStore = (CrudResourceStore) resourceStore;
            if (!CollectionUtils.isEmpty(resourceCache)) {
                resourceCache.forEach((type,resources) -> {
                    resources.forEach(resource -> crudResourceStore.addResource(type,resource));
                });
                resourceCache.clear();
            }
            if (!CollectionUtils.isEmpty(templateCache)) {
                templateCache.forEach((type, templates) -> {
                    templates.forEach(template -> crudResourceStore.addTemplate(type, template));
                });
                templateCache.clear();
            }
        }
        // 添加默认模板
        if (defaultTemplatePrefix != null) {
            DefaultBuiltInResources defaultBuiltInResources = new DefaultBuiltInResources(defaultTemplatePrefix);
            defaultBuiltInResources.addDefaultTemplate(resourceStore);
        }
        if (generator == null) {
            ResourceProviders resourceProviders = new ResourceProviders();
            DefaultImageCaptchaResourceManager resourceManager = new DefaultImageCaptchaResourceManager(resourceStore, resourceProviders);
            generator = new MultiImageCaptchaGenerator(resourceManager, imageTransform);
        }
//        if (generator instanceof MultiImageCaptchaGenerator) {
//            ((MultiImageCaptchaGenerator) generator).setFontWrappers(fontWrappers);
//        }
        if (validator == null) {
            validator = new SimpleImageCaptchaValidator();
        }
        if (interceptor == null) {
            interceptor = EmptyCaptchaInterceptor.INSTANCE;
        }
        // 增加前缀处理接口
        DefaultImageCaptchaApplication application = new DefaultImageCaptchaApplication(generator, validator, cacheStore, prop, interceptor);
        return application;
    }

    private void cacheResource(String captchaType, Resource imageResource) {
        resourceCache.computeIfAbsent(captchaType, k -> new ArrayList<>(4)).add(imageResource);
    }

    private void cacheTemplate(String captchaType, ResourceMap resourceMap) {
        templateCache.computeIfAbsent(captchaType, k -> new ArrayList<>(4)).add(resourceMap);
    }
}
