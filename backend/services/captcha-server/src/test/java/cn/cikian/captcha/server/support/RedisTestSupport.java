package cn.cikian.captcha.server.support;

import cn.cikian.crydis.service.Crydis;

import java.util.Set;

/**
 * <p>
 * 测试专用 Redis 清理工具：crydis 不提供 flushdb，用 SCAN 枚举键后批量删除
 * </p>
 *
 * <p>仅用于测试隔离，生产代码禁止调用。SCAN 不会像 KEYS 那样阻塞 Redis，
 * 但仍是遍历操作，因此只允许在测试数据库（database=15）执行。</p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class RedisTestSupport {

    private RedisTestSupport() {
    }

    /**
     * 清空当前 Redis 数据库；空集合不调用 delete（crydis 的 delete 不接受空数组）。
     */
    public static void flush() {
        Set<String> keys = Crydis.scan("*");
        if (keys == null || keys.isEmpty()) {
            return;
        }
        Crydis.delete(keys.toArray(new String[0]));
    }
}
