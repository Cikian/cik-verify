# captcha（Java 核心库）

纯 Java 的图片验证码生成与校验库：本地出题、本地判题，**不依赖 Spring**。
支持 `SLIDER`、`ROTATE`、`CONCAT`、`WORD_IMAGE_CLICK`、`POW` 五种类型。

## 安装（Maven 坐标）

仓库（发布在 Cikian 私服）：

```xml
<repositories>
  <repository>
    <id>CikianMaven</id>
    <url>https://mvnrep.cikian.cn/repository/public/</url>
  </repository>
</repositories>
```

依赖：

```xml
<dependency>
  <groupId>cn.cikian</groupId>
  <artifactId>captcha</artifactId>
  <version>1.0.0</version>
</dependency>
```

要求 JDK 8+（字节码为 `source/target 8`）。运行时只依赖 `slf4j-api`，日志实现由宿主提供。

## 快速开始

```java
import cn.cikian.captcha.application.ImageCaptchaApplication;
import cn.cikian.captcha.application.TACBuilder;
import cn.cikian.captcha.application.vo.ImageCaptchaVO;
import cn.cikian.captcha.common.constant.CaptchaTypeConstant;
import cn.cikian.captcha.common.response.ApiResponse;
import cn.cikian.captcha.resource.common.model.dto.Resource;
import cn.cikian.captcha.validator.common.model.dto.ImageCaptchaTrack;

// 1. 构建应用：进程内复用一个实例，不要每次请求都 build
ImageCaptchaApplication app = TACBuilder.builder()
        // 加载 jar 内置模板：slider_1 / slider_2 / rotate_1 与 SIMSUN 字体
        .addDefaultTemplate()
        // 背景图必须自己提供，资源类型支持 classpath / file / url
        .addResource(CaptchaTypeConstant.SLIDER,
                new Resource("classpath", "META-INF/cut-image/resource/1.jpg"))
        // 校验数据有效期（毫秒）；"default" 对未单独指定的类型生效
        .expire("default", 120000L)
        .build();
// 2. 生成验证码：把 data 直接返回给前端
ApiResponse<ImageCaptchaVO> generated = app.generateCaptcha(CaptchaTypeConstant.SLIDER);
ImageCaptchaVO captcha = generated.getData();   // id / backgroundImage / templateImage ...
// 3. 前端提交 id + 轨迹后校验（实际运行时由前端 JSON 反序列化得到）
ImageCaptchaTrack track = new ImageCaptchaTrack();
track.setBgImageWidth(600);
ImageCaptchaTrack.Track point = new ImageCaptchaTrack.Track();
point.setX(10f);
point.setY(0f);
point.setT(10f);
track.setTrackList(java.util.Collections.singletonList(point));
ApiResponse<?> result = app.matching(captcha.getId(), track);
if (result.isSuccess()) {
    // 校验通过，签发自己的业务凭证
}
// 4. 应用退出时释放缓存线程池等资源
app.close();
```

## 配置（TACBuilder）

| 配置项 | 默认值 | 说明 |
|---|---|---|
| `addDefaultTemplate()` | 不加载 | 从 `classpath:META-INF/cut-image/template` 加载内置模板与字体 |
| `addResource(type, resource)` | 无 | 背景图；`type` 为验证码类型，`resource` 支持 `classpath`/`file`/`url` |
| `addTemplate(type, resourceMap)` | 无 | 自定义模板（`active`、`fixed` 两张图） |
| `addFont(resource)` | 无 | `WORD_IMAGE_CLICK` 使用的字体 |
| `expire(type, ms)` | `20000` | 校验数据有效期；`type` 可写具体类型或 `"default"` |
| `prefix(prefix)` | `captcha` | 缓存 key 前缀，实际 key 为 `prefix:id` |
| `cached(size, waitTime, period, expireTime)` | 关闭 | 预生成缓存：队列长度 / 补充等待 / 扫描周期 / 空闲清理（默认 10、1000、5000、10 天） |
| `setCacheStore(store)` | `LocalCacheStore` | 校验数据存储；分布式部署需自行实现 `CacheStore` |
| `setResourceStore(store)` | `LocalMemoryResourceStore` | 资源存储 |
| `setTransform(transform)` | `Base64ImageTransform` | 图片输出，默认 `data:image/...;base64,...` |
| `setInterceptor(interceptor)` | `EmptyCaptchaInterceptor` | 生成/校验前后钩子 |

## 关键用法

**生成**：`generateCaptcha()` 默认 `SLIDER`；`generateCaptcha(type)` 指定类型；`generateCaptcha(CaptchaImageType.WEBP)` 输出 webp，`JPEG_PNG` 输出 jpg 背景 + png 模板。

**返回结构**：`ApiResponse.data` 是 `ImageCaptchaVO`，含 `id`、`type`、`backgroundImage`、`templateImage`（均为 base64 data URI）与宽高字段，可直接交给前端渲染。

**校验**：`matching(id, track)` 或 `matching(id, matchParam)`。`code=200` 通过；`4000` 表示校验数据已过期/已消费；`4001` 表示基础校验失败（含轨迹判定）。

**轨迹对象**：把前端提交的 `data` 反序列化为 `ImageCaptchaTrack`（含 `bgImageWidth`、`bgImageHeight`、`trackList` 等字段），直接传给 `matching`。`POW` 类型把 nonce 串放在 `ImageCaptchaTrack.data` 中。

## 注意事项

- 校验数据存 `CacheStore` 且**一次性消费**：无论成功失败，同一 `id` 都不能再次校验。
- 多实例部署必须把 `CacheStore` 换成分布式实现（如 Redis）；本地缓存只能单机使用。
- 内置资源仅用于演示：正式环境通过 `addResource` / `addFont` 提供自己的图片与字体，
  `WORD_IMAGE_CLICK` 必须配置字体。
- 答案只存在服务端缓存，前端只拿到图片和 `id`，不要额外下发校验答案。
- `POW` 不使用背景图，`trackList` 仍需非空且带 `bgImageWidth`（校验入口的通用参数）。
- `matching` 会先移除缓存，业务失败需重新走生成流程，不能靠重试同一 `id` 恢复。

## 相关文档

- 自建 HTTP 服务时的接口契约：[服务接口文档 v1](../../../docs/接口文档/服务接口文档-v1.md)
- Spring Boot 项目请直接用：[captcha-springboot-starter](../captcha-springboot-starter/README.md)
- 接入远程验证码服务（非本地生成）：[captcha-client-spring-boot-starter](../captcha-client-spring-boot-starter/README.md)
- 全部文档入口：[文档索引](../../../docs/文档索引.md)
