package cn.cikian.captcha.server.portal.common;

import cn.cikian.captcha.common.constant.CaptchaTypeConstant;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * <p>
 * 门户展示的验证码类型：名称/描述与接口契约一致，并统一定义类型展示顺序与默认类型
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public final class PortalCaptchaTypes {

    public record Type(String type, String name, String description) {
    }

    private static final List<Type> ALL = List.of(
            new Type(CaptchaTypeConstant.SLIDER, "滑动拼图", "拖动滑块对齐拼图缺口"),
            new Type(CaptchaTypeConstant.ROTATE, "旋转验证", "拖动滑块把图片转到正确角度"),
            new Type(CaptchaTypeConstant.CONCAT, "滑动还原", "拖动滑块还原被打乱的图片"),
            new Type(CaptchaTypeConstant.WORD_IMAGE_CLICK, "文字点选", "按顺序点击图片中的文字"),
            new Type(CaptchaTypeConstant.POW, "工作量证明", "自动完成轻量计算验证"));

    private PortalCaptchaTypes() {
    }

    public static List<Type> all() {
        return ALL;
    }

    /**
     * 按契约顺序过滤并排列允许类型
     */
    public static List<String> canonicalOrder(Collection<String> types) {
        List<String> result = new ArrayList<>();
        if (types == null || types.isEmpty()) {
            return result;
        }
        Set<String> allowed = new LinkedHashSet<>(types);
        for (Type type : ALL) {
            if (allowed.contains(type.type())) {
                result.add(type.type());
            }
        }
        return result;
    }

    /**
     * 套餐默认类型：优先 SLIDER，否则取契约顺序中的第一个
     */
    public static String defaultType(Collection<String> allowedTypes) {
        List<String> ordered = canonicalOrder(allowedTypes);
        if (ordered.isEmpty()) {
            return CaptchaTypeConstant.SLIDER;
        }
        return ordered.contains(CaptchaTypeConstant.SLIDER)
                ? CaptchaTypeConstant.SLIDER : ordered.get(0);
    }
}
