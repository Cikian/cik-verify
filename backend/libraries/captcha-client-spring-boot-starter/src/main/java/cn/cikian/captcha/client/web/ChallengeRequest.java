package cn.cikian.captcha.client.web;

/**
 * <p>
 * 下游 challenge 接口请求体
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public record ChallengeRequest(String type, String clientIp) {
}
