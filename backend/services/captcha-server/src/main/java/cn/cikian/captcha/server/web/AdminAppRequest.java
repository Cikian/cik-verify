package cn.cikian.captcha.server.web;

import java.util.List;

/**
 * <p>
 * 管理端应用创建/更新请求
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public record AdminAppRequest(
        String appId,
        Boolean enabled,
        List<String> allowedTypes,
        String defaultType,
        Quotas quotas,
        List<String> allowedIps,
        Integer ticketTtlSeconds) {

    public record Quotas(Integer challengePerMinute, Integer verifyPerMinute,
                         Integer challengePerDay) {
    }
}
