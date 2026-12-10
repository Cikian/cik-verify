package cn.cikian.captcha.server.portal.domain;

import cn.cikian.captcha.server.config.AppDefinition;

import java.util.Set;

/**
 * <p>
 * 套餐策略：应用数量上限、可用验证码类型、默认配额与 ticket TTL
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public record Plan(String code, String name, String description, int maxApps,
                   int ticketTtlSeconds, AppDefinition.QuotaLimits quotas,
                   Set<String> allowedTypes, boolean enabled, int sortOrder, boolean builtin) {

    public String defaultType() {
        return allowedTypes.isEmpty() ? "SLIDER" : allowedTypes.iterator().next();
    }
}
