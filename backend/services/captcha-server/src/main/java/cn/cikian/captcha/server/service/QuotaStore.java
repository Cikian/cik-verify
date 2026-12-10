package cn.cikian.captcha.server.service;

import cn.cikian.captcha.server.config.AppDefinition;

/**
 * <p>
 * 配额存储抽象；生产实现使用 Redis 原子自增（INCR + 条件 EXPIRE），测试可用内存实现
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface QuotaStore {

    enum Scope {
        CHALLENGE, VERIFY
    }

    QuotaResult acquire(String appId, Scope scope, AppDefinition.QuotaLimits limits);
}
