package cn.cikian.captcha.server.config;

import cn.cikian.captcha.resource.common.model.dto.Resource;
import cn.cikian.captcha.resource.impl.LocalMemoryResourceStore;
import cn.cikian.captcha.server.resource.ResourceRecord;
import cn.cikian.captcha.server.resource.ResourceRepository;
import cn.cikian.captcha.server.resource.ResourceStorageType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * <p>
 * 验证码资源库 Bean：启动时从 MySQL 资源表预加载，避免预生成缓存线程启动时资源为空
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Configuration(proxyBeanMethods = false)
public class CaptchaResourceConfiguration {

    private static final Logger log = LoggerFactory.getLogger(CaptchaResourceConfiguration.class);

    @Bean
    @ConditionalOnMissingBean(LocalMemoryResourceStore.class)
    public LocalMemoryResourceStore captchaResourceStore(ResourceRepository resourceRepository) {
        LocalMemoryResourceStore store = new LocalMemoryResourceStore();
        int added = 0;
        for (ResourceRecord record : resourceRepository.findEnabled()) {
            String type = switch (record.storageType()) {
                case CLASSPATH -> "classpath";
                case LOCAL -> "file";
                case OSS -> "url";
            };
            String data = record.storageType() == ResourceStorageType.OSS
                    ? record.publicUrl() : record.location();
            if (data == null || data.isBlank()) {
                continue;
            }
            store.addResource(record.captchaType(), new Resource(type, data, record.tag()));
            added++;
        }
        log.info("验证码资源预加载完成，启用资源数={}", added);
        return store;
    }
}
