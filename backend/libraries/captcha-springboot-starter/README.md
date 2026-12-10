# captcha-springboot-starter

把 `captcha` 核心库自动装配进 Spring Boot：配好 `captcha.*` 后直接注入 `ImageCaptchaApplication`
即可生成/校验验证码。Redis 由内置 **crydis** 提供，不配 Redis 就自动使用本地缓存。

## 安装（Maven 坐标）

仓库：`https://mvnrep.cikian.cn/repository/public/`（`id` 为 `CikianMaven`）。

```xml
<dependency>
  <groupId>cn.cikian</groupId>
  <artifactId>captcha-springboot-starter</artifactId>
  <version>1.0.0</version>
</dependency>
```

无需再引入 `spring-boot-starter-data-redis`。要求 Spring Boot 2.2+、JDK 8+；同时提供 `AutoConfiguration.imports`，Spring Boot 3/4 也可直接使用。

## 快速开始

`application.yml`：

```yaml
captcha:
  prefix: captcha:challenge      # 校验数据 key 前缀
  expire:
    default: 120000              # 校验数据有效期（毫秒）
  init-default-resource: true    # 加载内置模板与字体（不含背景图）
```

背景图必须自己提供，声明一个 `ResourceStore` Bean 覆盖默认实现（省略 Spring import）：

```java
import cn.cikian.captcha.resource.ResourceStore;
import cn.cikian.captcha.resource.common.model.dto.Resource;
import cn.cikian.captcha.resource.impl.LocalMemoryResourceStore;

@Configuration
public class CaptchaConfig {
    @Bean
    public ResourceStore captchaResourceStore() {
        LocalMemoryResourceStore store = new LocalMemoryResourceStore();
        store.addResource("SLIDER",
                new Resource("classpath", "META-INF/cut-image/resource/1.jpg"));
        return store;
    }
}
```

注入 `ImageCaptchaApplication`（由 starter 自动创建）即可使用（示例省略 import）：

```java
@Service
public class CaptchaService {
    private final ImageCaptchaApplication captcha;
    public CaptchaService(ImageCaptchaApplication captcha) {
        this.captcha = captcha;
    }
    public ApiResponse<ImageCaptchaVO> create() {
        return captcha.generateCaptcha(CaptchaTypeConstant.SLIDER);
    }
    public boolean check(String id, ImageCaptchaTrack track) {
        return captcha.matching(id, track).isSuccess();
    }
}
```

## 配置

| 配置项 | 默认值 | 说明 |
|---|---|---|
| `captcha.prefix` | `captcha` | 校验数据 key 前缀，实际 key 为 `prefix:id` |
| `captcha.expire.default` | `20000` | 校验数据默认有效期（毫秒） |
| `captcha.expire.<TYPE>` | 无 | 按类型覆盖，如 `captcha.expire.WORD_IMAGE_CLICK: 180000` |
| `captcha.init-default-resource` | `false` | 加载内置模板（slider_1/slider_2/rotate_1）与字体 |
| `captcha.font-path` | 无 | 字体列表；`WORD_IMAGE_CLICK` 必填，如 `classpath:.../SIMSUN.TTC` |
| `captcha.local-cache-enabled` | `false` | 预生成缓存开关 |
| `captcha.local-cache-size` | `10` | 每种类型的缓存队列长度 |
| `captcha.local-cache-wait-time` | `1000` | 缓存不足时的等待时间（毫秒） |
| `captcha.local-cache-period` | `5000` | 补充缓存的扫描周期（毫秒） |
| `captcha.local-cache-expire-time` | `10 天` | 空闲缓存清理时间（毫秒） |
| `captcha.secondary.enabled` | `false` | 校验成功时写一条二次验证记录 |

Redis 相关：`ck.crydis.*` 是内置 crydis 的配置（配置后校验数据与资源池都走 Redis）；也兼容 `spring.data.redis.*` / `spring.redis.*`；`captcha.redis.enabled=false` 可强制回落本地缓存。

## 关键用法

- **生成**：`generateCaptcha(type)` 返回 `ApiResponse<ImageCaptchaVO>`，直接给前端渲染。
- **校验**：`matching(id, track)`，`code=200` 通过；`4000` 过期/已消费，`4001` 轨迹不通过。
- **资源**：用 `ResourceStore` Bean 管理背景图/模板；使用 Redis 时 starter 会自动注册 `RedisResourceStore`，资源池 key 前缀为 `captcha:config:resource:`。
- **二次验证**：开启后校验成功会写记录，业务侧可调用 `SecondaryVerificationApplication#secondaryVerification(id)` 复核（需类型转换）。
- **覆盖 Bean**：`ImageCaptchaApplication`、`CacheStore`、`ResourceStore` 等均为 `@ConditionalOnMissingBean`，自定义同类型 Bean 即可替换默认实现。

## 注意事项

- 不配 Redis 时用本地缓存，**多实例之间无法互相校验**；生产多副本请配置 `ck.crydis.*`。
- 内置模板不含背景图，必须通过 `ResourceStore` 提供背景图，否则生成验证码失败。
- `WORD_IMAGE_CLICK` 必须配置 `captcha.font-path`；`init-default-resource=true` 会一并加载内置字体。
- Redis 由 crydis 访问，**不要**再引入 `spring-boot-starter-data-redis`；宿主自己声明 `cn.cikian:crydis` 时按 Maven 就近原则使用宿主版本。
- Redis 过期精度为秒，毫秒级 `expire` 按秒截断（不足 1 秒按 1 秒）；一次性消费用 `GETSET` + `DEL`，兼容 Redis 3.0，不使用 `GETDEL`/Lua。
- starter 只负责生成/校验，HTTP 接口需要自己写，契约见下方服务接口文档。

## 相关文档

- 纯 Java（无 Spring）用法：[captcha 核心库](../captcha/README.md)
- 接入远程验证码服务：[captcha-client-spring-boot-starter](../captcha-client-spring-boot-starter/README.md)
- 自建服务端接口契约：[服务接口文档 v1](../../../docs/接口文档/服务接口文档-v1.md)
- 全部文档入口：[文档索引](../../../docs/文档索引.md)
