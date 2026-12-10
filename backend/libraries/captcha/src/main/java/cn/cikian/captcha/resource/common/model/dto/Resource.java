package cn.cikian.captcha.resource.common.model.dto;

import cn.cikian.captcha.common.util.UUIDUtils;
import cn.cikian.captcha.resource.ResourceProvider;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * <p>
 * 资源对象
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Data
@NoArgsConstructor
public class Resource {
    /** 唯一ID. */
    private String id;
    /** 类型. */
    private String type;
    /** 数据,传输给 {@link ResourceProvider} 的参数 */
    public String data;
    /** 标签. */
    private String tag;
    /** 提示. */
    private String tip;
    /** 扩展. */
    private Object extra;

    public Resource(String type, String data) {
        this(type, data, null);
    }

    public Resource(String type, String data, String tag) {
        this(type, data, tag, null);
    }

    public Resource(String type, String data, String tag, String tip) {
        this(UUIDUtils.getUUID(), type, data, tag, tip);
    }

    public Resource(String id, String type, String data, String tag, String tip) {
        this.id = id;
        this.type = type;
        this.data = data;
        this.tag = tag;
        this.tip = tip;
    }

}
