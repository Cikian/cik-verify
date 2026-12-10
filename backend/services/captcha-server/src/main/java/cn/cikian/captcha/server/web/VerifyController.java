package cn.cikian.captcha.server.web;

import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.common.RequestContext;
import cn.cikian.captcha.server.config.AppDefinition;
import cn.cikian.captcha.server.service.VerifyService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * <p>
 * 对下游后端的 verify 接口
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
public class VerifyController {

    private final VerifyService verifyService;

    public VerifyController(VerifyService verifyService) {
        this.verifyService = verifyService;
    }

    @PostMapping("/verify")
    public ApiResponse<?> verify(@RequestBody(required = false) VerifyRequest body,
                                 HttpServletRequest request) {
        AppDefinition app = (AppDefinition) request.getAttribute(RequestContext.APP);
        if (body == null) {
            throw cn.cikian.captcha.server.common.ApiException.invalidParam("请求体不能为空");
        }
        return verifyService.verify(app, body.id(), body.data());
    }
}
