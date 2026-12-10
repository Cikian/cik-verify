package cn.cikian.captcha.spring.crydis;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * <p>
 * 判断是否配置了 Redis（支持 {@code ck.crydis.*}、{@code spring.data.redis.*}、{@code spring.redis.*}）
 * </p>
 *
 * @author Cikian
 * @version 1.0
 * @implNote
 * @see <a href="https://www.cikian.cn">https://www.cikian.cn</a>
 * @since 2026/10/19
 */
public class CrydisConfiguredCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return CrydisSupport.isRedisConfigured(context.getEnvironment());
    }
}
