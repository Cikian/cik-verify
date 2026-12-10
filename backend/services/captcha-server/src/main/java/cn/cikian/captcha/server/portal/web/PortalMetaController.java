package cn.cikian.captcha.server.portal.web;

import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.server.portal.domain.PortalUser;
import cn.cikian.captcha.server.portal.domain.PortalViews;
import cn.cikian.captcha.server.portal.service.PortalMetaService;
import cn.cikian.captcha.server.portal.service.PortalSessionService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * <p>
 * 门户公开接口：GET /portal/v1/meta（仅返回启用套餐与公开字段；登录时标记 current）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
@RestController
public class PortalMetaController {

    private final PortalMetaService metaService;
    private final PortalSessionService sessionService;

    public PortalMetaController(PortalMetaService metaService, PortalSessionService sessionService) {
        this.metaService = metaService;
        this.sessionService = sessionService;
    }

    @GetMapping("/portal/v1/meta")
    public ApiResponse<PortalViews.Meta> meta(HttpServletRequest request) {
        return ApiResponse.ofSuccess(metaService.meta(viewer(request)));
    }

    private java.util.Optional<PortalUser> viewer(HttpServletRequest request) {
        return sessionService.resolve(request)
                .map(PortalSessionService.SessionContext::user)
                .filter(PortalUser::isActive);
    }
}
