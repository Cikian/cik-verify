package cn.cikian.captcha.server.web;

import cn.cikian.captcha.application.vo.ImageCaptchaVO;
import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.RequestContext;
import cn.cikian.captcha.server.config.AppDefinition;
import cn.cikian.captcha.server.service.ChallengeService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * <p>
 * 对下游后端的 challenge 接口
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@RestController
@RequestMapping("/v1")
public class ChallengeController {

    private final ChallengeService challengeService;

    public ChallengeController(ChallengeService challengeService) {
        this.challengeService = challengeService;
    }

    @PostMapping("/challenge")
    public ApiResponse<ImageCaptchaVO> challenge(@RequestBody(required = false) ChallengeRequest body,
                                                 HttpServletRequest request) {
        AppDefinition app = (AppDefinition) request.getAttribute(RequestContext.APP);
        return challengeService.challenge(app, body == null ? null : body.type());
    }
}
