# backend —— Java 后端（Maven 多模块）

父 POM 在 `backend/pom.xml`，**所有 Maven 命令都在本目录执行**。

| 目录 | 用途 | 模块 | 是否发布 |
|---|---|---|---|
| [`libraries/`](libraries/) | 对外依赖库 | [captcha](libraries/captcha/README.md)、[captcha-springboot-starter](libraries/captcha-springboot-starter/README.md)、[captcha-client-spring-boot-starter](libraries/captcha-client-spring-boot-starter/README.md) | 发布到 Maven 私服 |
| [`services/`](services/) | 服务端 | [captcha-server](services/captcha-server/README.md)（可执行 jar） | 不发布，独立部署 |
| [`demos/`](demos/) | 演示工程 | [captcha-demo](demos/captcha-demo/README.md)（8090）、[captcha-showcase](demos/captcha-showcase/README.md)（8091） | 不发布 |

## 构建与测试

```bash
# 全量构建（跳过测试与 GPG 签名）
mvn -DskipTests -Dgpg.skip=true -Dmaven.javadoc.skip=true -Dmaven.source.skip=true clean install

# 只构建某个模块
mvn -pl :captcha-server -am package

# 测试
mvn -pl :captcha-server -DskipTests=false -Dgpg.skip=true test
mvn -pl :captcha-client-spring-boot-starter -DskipTests=false -Dgpg.skip=true test
mvn -pl :captcha-demo -am -DskipTests=false -Dgpg.skip=true test
```

## 环境要求

| 模块 | JDK |
|---|---|
| `libraries/captcha`、`libraries/captcha-springboot-starter` | Java 8 字节码 |
| `libraries/captcha-client-spring-boot-starter`、`services/captcha-server`、`demos/*` | JDK 17 |

本地启动、数据库与 Redis 配置见仓库根 [README](../README.md) 与 [使用与运维手册](../docs/接入与使用/使用与运维手册.md)。
