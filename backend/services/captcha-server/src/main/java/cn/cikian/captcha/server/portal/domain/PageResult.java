package cn.cikian.captcha.server.portal.domain;

import java.util.List;

/**
 * <p>
 * 管理端分页结果
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public record PageResult<T>(List<T> items, int page, int size, long total) {
}
