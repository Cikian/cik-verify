package cn.cikian.captcha.server.web;

import cn.cikian.captcha.validator.common.model.dto.ImageCaptchaTrack;

/**
 * <p>
 * challenge 请求体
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
