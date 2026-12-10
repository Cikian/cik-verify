package cn.cikian.captcha.server.service;

import cn.cikian.captcha.application.ImageCaptchaApplication;
import cn.cikian.captcha.application.vo.ImageCaptchaVO;
import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.generator.common.model.dto.GenerateParam;
import cn.cikian.captcha.generator.common.model.dto.ParamKeyEnum;
import cn.cikian.captcha.server.common.ApiException;
import cn.cikian.captcha.server.common.ErrorCode;
import cn.cikian.captcha.server.config.AppDefinition;
import cn.cikian.captcha.server.config.CaptchaServerProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * <p>
 * challenge 生成服务：多租户 ID 注入、类型白名单、配额前置检查
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Service
public class ChallengeService {

    private static final Logger log = LoggerFactory.getLogger(ChallengeService.class);

    private final ImageCaptchaApplication imageCaptchaApplication;
    private final QuotaService quotaService;
    private final CaptchaServerProperties properties;

    public ChallengeService(ImageCaptchaApplication imageCaptchaApplication, QuotaService quotaService,
                            CaptchaServerProperties properties) {
        this.imageCaptchaApplication = imageCaptchaApplication;
        this.quotaService = quotaService;
        this.properties = properties;
    }

    public ApiResponse<ImageCaptchaVO> challenge(AppDefinition app, String requestedType) {
        String type = requestedType == null || requestedType.isBlank()
                ? app.getDefaultType() : requestedType.trim().toUpperCase();
        if (!app.getAllowedTypes().contains(type)) {
            throw new ApiException(ErrorCode.EXPIRED, "验证码类型不支持");
        }
        quotaService.checkChallenge(app);

        String id = app.getAppId() + "_" + UUID.randomUUID().toString().replace("-", "");
        if (id.length() > properties.getMaxIdLength()) {
            throw ApiException.internal("验证码 ID 生成失败");
        }
        try {
            GenerateParam param = GenerateParam.builder().type(type).build();
            param.addParam(ParamKeyEnum.ID, id);
            ApiResponse<ImageCaptchaVO> response = imageCaptchaApplication.generateCaptcha(param);
            if (response == null || response.getCode() == null || response.getCode() != 200
                    || response.getData() == null) {
                throw ApiException.internal("验证码生成失败");
            }
            return response;
        } catch (ApiException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("challenge_generate_failed appId={} type={} error={}", app.getAppId(), type, e.toString());
            throw ApiException.internal("验证码生成失败");
        }
    }
}
