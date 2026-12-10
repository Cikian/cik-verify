package cn.cikian.captcha.client.ticket;

/**
 * <p>
 * 一次性 ticket 绑定信息
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public record TicketValue(String ip, String uaHash, long createdAt) {
}
