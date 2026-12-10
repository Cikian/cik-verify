package cn.cikian.captcha.client.web;

/**
 * <p>
 * 下游 verify 接口请求体（与前端 SDK 一致）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public record VerifyRequest(String id, Object data) {
}
