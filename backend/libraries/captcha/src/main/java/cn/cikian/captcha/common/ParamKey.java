package cn.cikian.captcha.common;

/**
 * <p>
 * 此接口的作用是在给 {@link AnyMap} 添加/获取参数时做一个类型限制和转换
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/7/20
 */
public interface ParamKey<T> {

    String getKey();

}
