package cn.cikian.captcha.application;

import lombok.Data;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * <p>
 * 验证码配置属性
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Data
public class ImageCaptchaProperties {
    /** 过期key prefix. */
    private String prefix = "captcha";
    /** 过期时间. */
    private Map<String, Long> expire = new HashMap<>();

    // 本地提前缓存
    private boolean localCacheEnabled = false;
    private int localCacheSize = 10;
    private int localCacheWaitTime = 1000;
    private int localCachePeriod = 5000;
    private Long localCacheExpireTime;
    private Set<String> localCacheIgnoredCacheFields;
}
