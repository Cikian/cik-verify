package cn.cikian.captcha.generator.common.model.dto;

import cn.cikian.captcha.common.AnyMap;
import lombok.Data;

/**
 * <p>
 * 自定义扩展数据
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
@Data
public class CustomData {

    /** 透传字段，用于传给前端. */
    private AnyMap viewData;
    /** 内部使用的字段数据. */
    private AnyMap data;
    /**
     * 扩展字段
     */
    public Object expand;

    public void putViewData(String key, Object data) {
        if (this.viewData == null) {
            this.viewData = new AnyMap();
        }
        this.viewData.put(key, data);
    }

    public void putData(String key, Object data) {
        if (this.data == null) {
            this.data = new AnyMap();
        }
        this.data.put(key, data);
    }
}
