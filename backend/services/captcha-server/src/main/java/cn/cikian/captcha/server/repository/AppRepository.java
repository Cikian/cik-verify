package cn.cikian.captcha.server.repository;

import cn.cikian.captcha.server.config.AppDefinition;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * <p>
 * 应用注册表持久化接口：生产实现为 MySQL，测试可使用内存实现
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface AppRepository {

    List<AppDefinition> loadAll();

    void create(AppDefinition app);

    void update(AppDefinition app);

    void delete(String appId);

    void updateEnabled(String appId, boolean enabled);

    void rotateSecret(String appId, String newSecret, Instant previousSecretExpiresAt);

    /**
     * 按套餐同步应用的类型/配额/TTL（只更新配置，不改名称与归属）。
     */
    void updateProvisioning(String appId, Set<String> allowedTypes, String defaultType,
                            AppDefinition.QuotaLimits quotas, int ticketTtlSeconds, String planCode);
}
