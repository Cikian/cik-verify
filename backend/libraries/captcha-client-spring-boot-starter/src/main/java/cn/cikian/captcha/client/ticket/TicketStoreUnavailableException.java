package cn.cikian.captcha.client.ticket;

/**
 * <p>
 * ticket 存储不可用：调用方必须按 fail-closed 处理
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public class TicketStoreUnavailableException extends RuntimeException {

    public TicketStoreUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
