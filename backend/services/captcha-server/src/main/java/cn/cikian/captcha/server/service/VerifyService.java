package cn.cikian.captcha.server.service;

import cn.cikian.captcha.application.ImageCaptchaApplication;
import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.config.AppDefinition;
import cn.cikian.captcha.server.config.CaptchaServerProperties;
import cn.cikian.captcha.validator.common.model.dto.ImageCaptchaTrack;
import cn.cikian.captcha.validator.common.model.dto.MatchParam;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.regex.Pattern;

/**
 * <p>
 * verify 校验服务：租户前缀校验、轨迹边界校验、配额检查、核心库一次性校验
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Service
public class VerifyService {

    private static final Logger log = LoggerFactory.getLogger(VerifyService.class);
    private static final Pattern ID_PATTERN = Pattern.compile("^[a-z0-9_-]+$");

    private final ImageCaptchaApplication imageCaptchaApplication;
    private final QuotaService quotaService;
    private final CaptchaServerProperties properties;

    public VerifyService(ImageCaptchaApplication imageCaptchaApplication, QuotaService quotaService,
                         CaptchaServerProperties properties) {
        this.imageCaptchaApplication = imageCaptchaApplication;
        this.quotaService = quotaService;
        this.properties = properties;
    }

    public ApiResponse<?> verify(AppDefinition app, String id, ImageCaptchaTrack track) {
        validateId(app, id);
        validateTrack(track);
        quotaService.checkVerify(app);
        try {
            ApiResponse<?> result = imageCaptchaApplication.matching(id, new MatchParam(track));
            if (result == null || result.getCode() == null) {
                throw ApiException.internal("验证服务异常");
            }
            return switch (result.getCode()) {
                case 200, 4000, 4001 -> result;
                case 403 -> throw ApiException.invalidParam("参数非法");
                default -> throw ApiException.internal("验证服务异常");
            };
        } catch (ApiException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("verify_failed appId={} error={}", app.getAppId(), e.toString());
            throw ApiException.internal("验证服务异常");
        }
    }

    private void validateId(AppDefinition app, String id) {
        if (id == null || id.isBlank() || id.length() > properties.getMaxIdLength()
                || !ID_PATTERN.matcher(id).matches()
                || !id.startsWith(app.getAppId() + "_")) {
            throw ApiException.invalidParam("验证码 ID 非法");
        }
    }

    private void validateTrack(ImageCaptchaTrack track) {
        if (track == null || track.getTrackList() == null || track.getTrackList().isEmpty()
                || track.getTrackList().size() > properties.getMaxTrackPoints()) {
            throw ApiException.invalidParam("轨迹数据非法");
        }
    }
}
