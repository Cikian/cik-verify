package cn.cikian.captcha.common.response;


/**
 * <p>
 * 统一返回状态码定义
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface ApiResponseStatusConstant {

    /**
     * 成功.
     */
    CodeDefinition SUCCESS = new CodeDefinition(200, "OK");

    CodeDefinition NOT_VALID_PARAM = new CodeDefinition(403, "无效参数");

    CodeDefinition INTERNAL_SERVER_ERROR = new CodeDefinition(500, "未知的内部错误");

    CodeDefinition EXPIRED = new CodeDefinition(4000, "已失效");

    CodeDefinition BASIC_CHECK_FAIL = new CodeDefinition(4001, "基础校验失败");



}
