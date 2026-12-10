package cn.cikian.captcha.client.ticket;

import java.time.Duration;

/**
 * <p>
 * ticket 存储抽象：生产使用项目自己的 Redis，消费必须原子
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface TicketStore {

    void save(String appId, String ticket, TicketValue value, Duration ttl);

    /**
     * 原子获取并删除
     */
    TicketValue consume(String appId, String ticket);

    /**
     * 只读取不删除
     */
    TicketValue peek(String appId, String ticket);
}
