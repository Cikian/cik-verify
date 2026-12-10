package cn.cikian.captcha.common.response;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * <p>
 * code 定义
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Data
@AllArgsConstructor
public class CodeDefinition {

    private Integer code;
    private String message;
}
