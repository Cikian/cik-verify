<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import { ExternalLink, ShieldCheck } from 'lucide-vue-next'
import CodeBlock from '@/components/ui/CodeBlock.vue'
import TypeIcon from '@/components/ui/TypeIcon.vue'
import { CAPTCHA_TYPE_FALLBACK } from '@/api/types'
import { useMeta } from '@/stores/meta'

const { meta } = useMeta()
const supportEmail = computed(() => meta.value.service.supportEmail || 'support@cikian.cn')
const serviceName = computed(() => meta.value.service.name || 'CikVerify')

const toc = [
  { id: 'quickstart', label: '快速开始' },
  { id: 'credential', label: '应用凭证' },
  { id: 'frontend', label: '前端接入' },
  { id: 'backend', label: '后端接入' },
  { id: 'types', label: '验证码类型' },
  { id: 'errors', label: '错误码' },
  { id: 'security', label: '安全清单' },
  { id: 'faq', label: '常见问题' },
]

const jsSnippet = `import { createCaptcha } from '@cikian/captcha-web'

const captcha = createCaptcha({
  challengeUrl: '/api/captcha/challenge',
  verifyUrl: '/api/captcha/verify',
})

export async function sendCode() {
  try {
    const ticket = await captcha.open()      // 用户完成验证后 resolve
    await fetch('/api/your-business', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ captchaTicket: ticket }),
    })
  } catch (error) {
    if (error.reason !== 'closed') console.warn('[captcha]', error.reason)
  }
}`

const vueSnippet = `// main.ts
import { createApp } from 'vue'
import { CaptchaPlugin } from '@cikian/captcha-web/vue3'
import App from './App.vue'

createApp(App)
  .use(CaptchaPlugin, {
    challengeUrl: '/api/captcha/challenge',
    verifyUrl: '/api/captcha/verify',
  })
  .mount('#app')

// 组件内
import { useCaptcha } from '@cikian/captcha-web/vue3'
const captcha = useCaptcha()
const ticket = await captcha.open()`

const javaYamlSnippet = `# application.yml（宿主后端）
ck:
  captcha:
    service-url: https://cap.cikian.cn
    app-id: ck3f9x2ab7              # 控制台创建应用后获得
    app-secret: \${CAPTCHA_APP_SECRET} # 只放环境变量，禁止写入前端/仓库
    ticket-store: redis
    ticket-ttl-seconds: 120
  crydis:                            # 你自己的 Redis（ticket 存储）
    host: \${REDIS_HOST:127.0.0.1}
    port: \${REDIS_PORT:6379}
    database: \${REDIS_DB:0}`

const javaConsumeSnippet = `@Service
public class VerifyService {

    private final CaptchaTicketService ticketService;

    public VerifyService(CaptchaTicketService ticketService) {
        this.ticketService = ticketService;
    }

    public void check(String ticket, HttpServletRequest request) {
        // 一次性消费；失败一律拒绝业务
        if (!ticketService.consume(ticket, request)) {
            throw new IllegalStateException("请先完成安全验证");
        }
    }
}`

const nodeSnippet = `import { CaptchaClient, RedisTicketStore } from '@cikian/captcha-client';

const ticketStore = await RedisTicketStore.create({ url: process.env.REDIS_URL! });

const client = new CaptchaClient({
  serviceUrl: 'https://cap.cikian.cn',
  appId: process.env.CAPTCHA_APP_ID!,
  appSecret: process.env.CAPTCHA_APP_SECRET!,
  ticketStore,
});

const ok = await client.consumeTicket(ticket, {
  ip: req.ip,
  userAgent: req.headers['user-agent'] ?? '',
});
if (!ok) return res.status(400).json({ code: 4000, msg: '请先完成安全验证' });`

const portalErrors = [
  { code: '403', http: '400', label: '参数非法 / 密码不合规' },
  { code: '4012', http: '401', label: '未登录或会话已过期' },
  { code: '4032', http: '403', label: '无权限' },
  { code: '4100', http: '200', label: '邮箱验证码错误或已过期' },
  { code: '4101', http: '200', label: '邮箱或密码错误 / 当前密码错误' },
  { code: '4102', http: '200', label: '尝试次数过多，账号临时锁定' },
  { code: '4103', http: '403', label: '账号已被禁用' },
  { code: '4104', http: '200', label: '需要先完成人机验证' },
  { code: '4105', http: '200', label: '人机验证 ticket 无效或已使用' },
  { code: '4106', http: '200', label: '应用数量已达套餐上限' },
  { code: '4107', http: '404', label: '应用或资源不存在' },
  { code: '4108', http: '200', label: '邮箱已注册' },
  { code: '4109', http: '200', label: '套餐不可用' },
  { code: '4291', http: '429', label: '请求过于频繁（按 Retry-After 退避）' },
  { code: '5000', http: '500', label: '内部错误' },
]

const captchaErrors = [
  { code: '4000', http: '200', label: 'challenge 失效 / 类型不支持，重新获取' },
  { code: '4001', http: '200', label: '轨迹校验失败，重新验证' },
  { code: '4010', http: '401', label: '签名 / 时间戳 / nonce 错误' },
  { code: '4030', http: '403', label: '应用禁用或 IP 不允许' },
  { code: '4290', http: '429', label: '配额超限，按 Retry-After 重试' },
  { code: '5000', http: '500', label: '服务端内部错误（fail-closed）' },
]

const securityChecks = [
  'appSecret 只放后端环境变量或配置中心，禁止写入前端、Git 或日志。',
  '生产使用 HTTPS；本地回环地址才允许 http。',
  'ticket 存你自己的 Redis，一次性消费，Redis 故障按失败处理。',
  '业务接口先消费 ticket 成功，再执行业务逻辑，不要绕过验证码。',
  '限制 /api/captcha/** 请求体大小（建议 ≤ 256KB）并做频率限制。',
  'CSP 放行官方 CDN https://cdn.cap.cikian.cn（或自托管 tac 路径）。',
  '服务器保持 NTP 时间同步，签名时间戳有窗口限制。',
  '定期轮换 secret；轮换后旧 secret 保留 7 天，及时更新调用方。',
]
</script>

<template>
  <div class="docs">
    <header class="docs__head">
      <div>
        <h2 class="docs__title">接入文档</h2>
        <p class="docs__desc">
          面向宿主项目开发/运维：在 Java 或 Node.js 后端配置 {{ serviceName }}，并在 Vue / 原生前端打开验证码。
          浏览器只访问你自己的同源接口，appSecret 始终留在后端。
        </p>
        <div class="docs__head-meta">
          <span class="ui-badge ui-badge--brand">
            <ShieldCheck :size="12" aria-hidden="true" />
            接口契约 v1
          </span>
          <span class="ui-badge">前端 @cikian/captcha-web 1.0.0</span>
          <span class="ui-badge">Java starter / Node client</span>
        </div>
      </div>
      <a :href="`mailto:${supportEmail}`" class="ui-btn ui-btn--secondary ui-btn--sm docs__support">
        联系支持
        <ExternalLink :size="14" aria-hidden="true" />
      </a>
    </header>

    <div class="docs__layout">
      <nav class="docs__toc" aria-label="文档目录">
        <p class="docs__toc-title">目录</p>
        <a v-for="item in toc" :key="item.id" :href="`#${item.id}`" class="docs__toc-link">
          {{ item.label }}
        </a>
        <div class="docs__toc-tip">
          文档内容与实际接口契约一致；如发现缺口，请联系
          <a :href="`mailto:${supportEmail}`">{{ supportEmail }}</a>。
        </div>
      </nav>

      <article class="docs__content">
        <!-- 快速开始 -->
        <section id="quickstart" class="docs-section">
          <h3 class="docs-section__title">快速开始</h3>
          <p class="docs-section__text">
            完成一次接入只需要三步：在控制台创建应用拿到 appId / appSecret，把凭证配置到你的后端，
            在前端用 <code class="mono">@cikian/captcha-web</code> 打开验证码。
          </p>

          <ol class="docs-steps">
            <li>
              <span class="docs-steps__index mono">01</span>
              <div>
                <p class="docs-steps__title">创建应用</p>
                <p class="docs-steps__desc">
                  <RouterLink :to="{ name: 'apps' }">应用管理 → 创建应用</RouterLink>，系统生成 appId 并一次性展示 appSecret。
                </p>
              </div>
            </li>
            <li>
              <span class="docs-steps__index mono">02</span>
              <div>
                <p class="docs-steps__title">后端配置</p>
                <p class="docs-steps__desc">
                  引入 Java starter 或 Node client，把服务地址与凭证写入配置，ticket 存你自己的 Redis。
                </p>
              </div>
            </li>
            <li>
              <span class="docs-steps__index mono">03</span>
              <div>
                <p class="docs-steps__title">前端调用</p>
                <p class="docs-steps__desc">
                  安装 <code class="mono">@cikian/captcha-web</code>，在关键操作前调用 <code class="mono">captcha.open()</code> 拿 ticket。
                </p>
              </div>
            </li>
          </ol>

          <div class="ui-notice ui-notice--info docs-section__notice">
            <ShieldCheck :size="18" aria-hidden="true" />
            <div>
              <p class="ui-notice__title">验证码服务地址</p>
              <p class="ui-notice__text">
                你的后端调用 <code class="mono">https://cap.cikian.cn</code>；浏览器不直接访问该地址，
                只访问你后端的 <code class="mono">/api/captcha/challenge</code> 与
                <code class="mono">/api/captcha/verify</code>。
              </p>
            </div>
          </div>
        </section>

        <!-- 应用凭证 -->
        <section id="credential" class="docs-section">
          <h3 class="docs-section__title">应用凭证</h3>
          <dl class="docs-kv">
            <div>
              <dt>appId</dt>
              <dd>公开标识，用于后端签名时标明应用身份；可出现在配置中，但不是密钥。</dd>
            </div>
            <div>
              <dt>appSecret</dt>
              <dd>
                43 字符 base64url 密钥，<strong>只在创建 / 轮换时明文返回一次</strong>；
                服务端不提供查询接口，丢失后只能轮换。
              </dd>
            </div>
            <div>
              <dt>轮换</dt>
              <dd>旧 secret 保留 7 天用于平滑切换，请在到期前更新所有调用方。</dd>
            </div>
            <div>
              <dt>启停</dt>
              <dd>停用后该应用的 challenge / verify 调用会立即被拒绝（4030），重新启用即可恢复。</dd>
            </div>
          </dl>
        </section>

        <!-- 前端接入 -->
        <section id="frontend" class="docs-section">
          <h3 class="docs-section__title">前端接入</h3>
          <p class="docs-section__text">
            安装 npm 包。默认从官方 CDN <code class="mono">https://cdn.cap.cikian.cn/assets/tac</code>
            加载 tac 资源，<strong>无需复制静态文件</strong>；只有自托管时才配置
            <code class="mono">assetBaseUrl</code>。
          </p>
          <CodeBlock label="安装依赖" language="bash" code="npm install @cikian/captcha-web" />
          <CodeBlock label="原生 JS / TypeScript" language="ts" :code="jsSnippet" />
          <CodeBlock label="Vue 3" language="ts" :code="vueSnippet" />

          <div class="ui-notice docs-section__notice">
            <div>
              <p class="ui-notice__title">Nuxt / SSR</p>
              <p class="ui-notice__text">
                模块导入不访问 window；<code class="mono">open()</code> 只在客户端点击回调里调用，
                Nuxt 中用 <code class="mono">&lt;ClientOnly&gt;</code> 包裹触发按钮即可。
              </p>
            </div>
          </div>

          <p class="docs-section__text">
            用户关闭弹窗默认 reject <code class="mono">{ reason: 'closed' }</code>；普通校验失败会自动刷新，
            不会 reject 到调用方。其他常见 reason：<code class="mono">resource-load</code>（CDN/CSP/网络）、
            <code class="mono">timeout</code>、<code class="mono">ticket-missing</code>、
            <code class="mono">unsupported</code>（SSR 环境调用）。
          </p>
        </section>

        <!-- 后端接入 -->
        <section id="backend" class="docs-section">
          <h3 class="docs-section__title">后端接入</h3>
          <p class="docs-section__text">
            Java 使用 <code class="mono">captcha-client-spring-boot-starter</code>（JDK 17 + Spring Boot 4.x），
            启动后自动注册 <code class="mono">/api/captcha/challenge</code> 与
            <code class="mono">/api/captcha/verify</code> 两个接口。
          </p>
          <CodeBlock label="Java · application.yml" language="yaml" :code="javaYamlSnippet" />
          <CodeBlock label="Java · 消费 ticket" language="java" :code="javaConsumeSnippet" />
          <p class="docs-section__text">
            Node.js 使用 <code class="mono">@cikian/captcha-client</code>，提供 Express / h3 / Fastify 适配器，
            以及 <code class="mono">consumeTicket</code> 一次性消费方法。
          </p>
          <CodeBlock label="Node · 消费 ticket" language="ts" :code="nodeSnippet" />
          <div class="ui-notice ui-notice--warning docs-section__notice">
            <div>
              <p class="ui-notice__title">生产必须使用 Redis ticket store</p>
              <p class="ui-notice__text">
                内存 ticket 只适合本地单机开发；多实例部署时所有实例必须共享同一个 Redis，
                并保持服务器时间同步。
              </p>
            </div>
          </div>
        </section>

        <!-- 验证码类型 -->
        <section id="types" class="docs-section">
          <h3 class="docs-section__title">验证码类型</h3>
          <div class="docs-types">
            <div v-for="type in CAPTCHA_TYPE_FALLBACK" :key="type.type" class="docs-types__item">
              <span class="docs-types__icon" aria-hidden="true">
                <TypeIcon :type="type.type" :size="18" />
              </span>
              <div>
                <p class="docs-types__name">
                  {{ type.name }}
                  <span class="mono docs-types__code">{{ type.type }}</span>
                </p>
                <p class="docs-types__desc">{{ type.description }}</p>
              </div>
            </div>
          </div>
          <p class="docs-section__text">
            请求 challenge 时可传 <code class="mono">type</code> 覆盖应用默认类型；不传则使用服务端 defaultType。
            应用允许的类型由套餐决定，体验版开放 SLIDER / ROTATE。
          </p>
        </section>

        <!-- 错误码 -->
        <section id="errors" class="docs-section">
          <h3 class="docs-section__title">错误码</h3>
          <p class="docs-section__text">门户接口（<code class="mono">/portal/v1/**</code>）与验证码服务统一使用业务码：</p>
          <div class="ui-table-wrap docs-table">
            <table class="ui-table">
              <thead>
                <tr>
                  <th scope="col">code</th>
                  <th scope="col">HTTP</th>
                  <th scope="col">含义</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in portalErrors" :key="item.code">
                  <td class="mono">{{ item.code }}</td>
                  <td class="mono">{{ item.http }}</td>
                  <td>{{ item.label }}</td>
                </tr>
              </tbody>
            </table>
          </div>

          <p class="docs-section__text docs-section__text--spaced">
            验证码服务（由你的后端转发调用）常见错误：
          </p>
          <div class="ui-table-wrap docs-table">
            <table class="ui-table">
              <thead>
                <tr>
                  <th scope="col">code</th>
                  <th scope="col">HTTP</th>
                  <th scope="col">含义</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="item in captchaErrors" :key="item.code">
                  <td class="mono">{{ item.code }}</td>
                  <td class="mono">{{ item.http }}</td>
                  <td>{{ item.label }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </section>

        <!-- 安全清单 -->
        <section id="security" class="docs-section">
          <h3 class="docs-section__title">安全清单</h3>
          <ul class="docs-checks">
            <li v-for="item in securityChecks" :key="item">
              <ShieldCheck :size="15" aria-hidden="true" />
              <span>{{ item }}</span>
            </li>
          </ul>
        </section>

        <!-- 常见问题 -->
        <section id="faq" class="docs-section">
          <h3 class="docs-section__title">常见问题</h3>

          <details class="docs-faq">
            <summary>验证码服务需要浏览器直接访问吗？</summary>
            <p>不需要。浏览器只访问你的同源接口；你的后端签名后访问验证码服务。前端弹窗资源来自官方 CDN。</p>
          </details>
          <details class="docs-faq">
            <summary>ticket 可以复用吗？</summary>
            <p>不可以。ticket 一次性、默认 120 秒有效，并绑定客户端 IP / UA；消费失败需要重新验证。</p>
          </details>
          <details class="docs-faq">
            <summary>verify 成功但没有拿到 ticket？</summary>
            <p>确认你的后端使用本平台接入包转发 verify，而不是自行拼接 HTTP 请求；接入包会签发 ticket 并写入你的 Redis。</p>
          </details>
          <details class="docs-faq">
            <summary>如何自定义验证码主题或文案？</summary>
            <p>
              通过 <code class="mono">createCaptcha({ theme, locale, messages })</code> 配置；
              主题只支持透传 tac 样式字段，不要复制或修改前端源码。
            </p>
          </details>
          <details class="docs-faq">
            <summary>验证码服务不可用时会怎样？</summary>
            <p>接入包 fail-closed：业务应拒绝执行并提示「验证服务暂不可用」，不要绕过验证码放行。</p>
          </details>
        </section>
      </article>
    </div>
  </div>
</template>

<style scoped>
.docs {
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.docs__head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
}

.docs__title {
  font-size: var(--text-2xl);
}

.docs__desc {
  margin-top: var(--space-xs);
  max-width: 80ch;
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.8;
}

.docs__head-meta {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-xs);
  margin-top: var(--space-md);
}

.docs__support {
  flex: none;
}

.docs__layout {
  display: grid;
  grid-template-columns: 220px minmax(0, 1fr);
  gap: var(--space-xl);
  align-items: start;
}

.docs__toc {
  position: sticky;
  top: calc(var(--header-height) + var(--space-lg));
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: var(--space-md);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  background: rgba(255, 255, 255, 0.7);
}

.docs__toc-title {
  margin-bottom: var(--space-sm);
  color: var(--color-text-subtle);
  font-size: 0.6875rem;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}

.docs__toc-link {
  padding: 6px 8px;
  border-radius: var(--radius-xs);
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
  transition:
    background-color var(--duration-fast) var(--ease-standard),
    color var(--duration-fast) var(--ease-standard);
}

.docs__toc-link:hover {
  background: var(--brand-50);
  color: var(--brand-700);
  text-decoration: none;
}

.docs__toc-tip {
  margin-top: var(--space-md);
  padding-top: var(--space-sm);
  border-top: 1px solid var(--color-border);
  color: var(--color-text-subtle);
  font-size: 0.6875rem;
  line-height: 1.6;
}

.docs__content {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: var(--space-lg);
}

.docs-section {
  padding: var(--space-lg);
  border: 1px solid var(--color-border);
  border-radius: var(--radius-lg);
  background: var(--color-surface);
  box-shadow: var(--shadow-xs);
  scroll-margin-top: calc(var(--header-height) + var(--space-lg));
}

.docs-section__title {
  font-size: var(--text-lg);
  margin-bottom: var(--space-sm);
}

.docs-section__text {
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
  line-height: 1.8;
}

.docs-section__text code {
  padding: 1px 5px;
  border-radius: var(--radius-xs);
  background: var(--color-surface-sunken);
  border: 1px solid var(--color-border);
  color: var(--brand-700);
  font-size: 0.9em;
}

.docs-section__text--spaced {
  margin-top: var(--space-lg);
}

.docs-section__notice {
  margin-top: var(--space-md);
}

.docs-steps {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
  margin-block: var(--space-md);
}

.docs-steps li {
  display: flex;
  gap: var(--space-md);
  padding: var(--space-md);
  border-radius: var(--radius-md);
  border: 1px solid var(--color-border);
  background: var(--color-surface-muted);
}

.docs-steps__index {
  color: var(--brand-500);
  font-weight: 600;
  font-size: var(--text-sm);
  flex: none;
}

.docs-steps__title {
  font-weight: 600;
  font-size: var(--text-sm);
}

.docs-steps__desc {
  margin-top: 2px;
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.7;
}

.docs-kv {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
  margin: var(--space-sm) 0 0;
}

.docs-kv > div {
  display: grid;
  grid-template-columns: 110px minmax(0, 1fr);
  gap: var(--space-md);
  padding: var(--space-sm) 0;
  border-bottom: 1px dashed var(--color-border);
}

.docs-kv > div:last-child {
  border-bottom: none;
}

.docs-kv dt {
  color: var(--color-text);
  font-family: var(--font-mono);
  font-size: var(--text-sm);
  font-weight: 600;
}

.docs-kv dd {
  margin: 0;
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
  line-height: 1.7;
}

.docs-types {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-sm);
  margin-block: var(--space-md);
}

.docs-types__item {
  display: flex;
  gap: var(--space-sm);
  padding: var(--space-md);
  border-radius: var(--radius-md);
  border: 1px solid var(--color-border);
  background: var(--color-surface-muted);
}

.docs-types__icon {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  flex: none;
  border-radius: var(--radius-sm);
  background: var(--brand-gradient-soft);
  color: var(--brand-600);
}

.docs-types__name {
  font-weight: 600;
  font-size: var(--text-sm);
}

.docs-types__code {
  margin-left: 6px;
  color: var(--color-text-subtle);
  font-size: 0.6875rem;
  font-weight: 500;
}

.docs-types__desc {
  margin-top: 2px;
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.docs-table {
  margin-top: var(--space-sm);
}

.docs-checks {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
  margin-top: var(--space-sm);
}

.docs-checks li {
  display: flex;
  align-items: flex-start;
  gap: var(--space-sm);
  color: var(--color-text-secondary);
  font-size: var(--text-sm);
  line-height: 1.7;
}

.docs-checks svg {
  flex: none;
  margin-top: 3px;
  color: var(--color-success);
}

.docs-faq {
  border: 1px solid var(--color-border);
  border-radius: var(--radius-md);
  padding: var(--space-sm) var(--space-md);
  margin-top: var(--space-sm);
}

.docs-faq summary {
  cursor: pointer;
  font-weight: 600;
  font-size: var(--text-sm);
  padding-block: 4px;
}

.docs-faq p {
  margin-top: var(--space-sm);
  color: var(--color-text-muted);
  font-size: var(--text-sm);
  line-height: 1.8;
}

@media (max-width: 1023.98px) {
  .docs__layout {
    grid-template-columns: 1fr;
  }

  .docs__toc {
    position: static;
    flex-direction: row;
    flex-wrap: wrap;
    align-items: center;
  }

  .docs__toc-title,
  .docs__toc-tip {
    display: none;
  }
}

@media (max-width: 640px) {
  .docs-section {
    padding: var(--space-md);
  }

  .docs-types {
    grid-template-columns: 1fr;
  }

  .docs-kv > div {
    grid-template-columns: 1fr;
    gap: 2px;
  }
}
</style>
