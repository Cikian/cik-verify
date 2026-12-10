package cn.cikian.captcha.server.security;

import java.time.Duration;

/**
 * <p>
 * nonce 防重放存储
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface NonceStore {

    /**
     * 尝试占用 nonce；返回 true 表示首次使用
     */
    boolean acquire(String appId, String nonce, Duration ttl);
}
