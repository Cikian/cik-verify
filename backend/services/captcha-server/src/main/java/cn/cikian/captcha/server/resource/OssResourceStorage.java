package cn.cikian.captcha.server.resource;

import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.config.CaptchaServerProperties;
import cn.cikian.oss.enmus.ExistAction;
import cn.cikian.oss.enmus.OssTypeEnum;
import cn.cikian.oss.model.CikOssConfiguration;
import cn.cikian.oss.service.OssServiceContext;
import cn.cikian.oss.service.impl.UpyunServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URL;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * <p>
 * 基于 cik-oss 的对象存储上传/删除；当前按又拍云配置初始化
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Component
public class OssResourceStorage {

    private static final Logger log = LoggerFactory.getLogger(OssResourceStorage.class);

    private final CaptchaServerProperties.Oss properties;
    private volatile OssServiceContext context;

    public OssResourceStorage(CaptchaServerProperties properties) {
        this.properties = properties.getOss();
    }

    public boolean isEnabled() {
        return properties.isEnabled()
                && hasText(properties.getEndpoint())
                && hasText(properties.getBucket())
                && hasText(properties.getAccessKey())
                && hasText(properties.getSecretKey());
    }

    public StoredObject upload(byte[] bytes, String captchaType, String extension) {
        if (!isEnabled()) {
            throw ApiException.invalidParam("OSS 未启用或配置不完整，无法上传");
        }
        String objectKey = buildObjectKey(captchaType, extension);
        try {
            URL url = context().putObject(objectKey, bytes);
            String publicUrl = url == null ? null : url.toString();
            if (publicUrl == null) {
                URL fallback = context().getObjectUrl(objectKey);
                publicUrl = fallback == null ? null : fallback.toString();
            }
            log.info("captcha_resource_oss_upload objectKey={} url={}", objectKey, publicUrl);
            return new StoredObject(objectKey, publicUrl, objectKey);
        } catch (RuntimeException e) {
            log.warn("captcha_resource_oss_upload_failed objectKey={} error={}", objectKey, e.getMessage());
            throw ApiException.internal("OSS 上传失败");
        }
    }

    public void delete(String objectKey) {
        if (!isEnabled() || !hasText(objectKey)) {
            return;
        }
        try {
            context().deleteObject(objectKey);
        } catch (RuntimeException e) {
            log.warn("captcha_resource_oss_delete_failed objectKey={} error={}", objectKey, e.getMessage());
        }
    }

    private String buildObjectKey(String captchaType, String extension) {
        String prefix = trimSlashes(properties.getObjectDirPrefix());
        String type = captchaType.toLowerCase(Locale.ROOT);
        String name = UUID.randomUUID().toString().replace("-", "") + extension;
        return (prefix.isEmpty() ? "" : prefix + "/") + "captcha/" + type + "/" + name;
    }

    private OssServiceContext context() {
        OssServiceContext current = context;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (context == null) {
                context = buildContext();
            }
            return context;
        }
    }

    private OssServiceContext buildContext() {
        CikOssConfiguration configuration = new CikOssConfiguration();
        configuration.setEnable(true);
        configuration.setProvider(OssTypeEnum.valueOf(properties.getProvider().trim().toUpperCase(Locale.ROOT)));
        configuration.setEndpoint(properties.getEndpoint().trim());
        configuration.setBucket(properties.getBucket().trim());
        configuration.setAccessKey(properties.getAccessKey().trim());
        configuration.setSecretKey(properties.getSecretKey().trim());
        configuration.setUrlPrefix(hasText(properties.getUrlPrefix())
                ? properties.getUrlPrefix().trim() : properties.getEndpoint().trim());
        configuration.setExistAction(ExistAction.COVER);
        configuration.setApiDomain("AUTO");
        UpyunServiceImpl upyun = new UpyunServiceImpl(configuration);
        upyun.createClient();
        return new OssServiceContext(List.of(upyun), configuration);
    }

    private static String trimSlashes(String value) {
        if (value == null) {
            return "";
        }
        return value.trim().replace('\\', '/').replaceAll("^/+", "").replaceAll("/+$", "");
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
