import { describe, expect, it, vi } from 'vitest';
import { buildCanonical, hmacSha256Hex } from '../src/canonical.js';
import { CaptchaClient, resolveServiceTarget } from '../src/client.js';
import { CaptchaClientError } from '../src/errors.js';
import { MemoryTicketStore } from '../src/ticket/memory.js';
import type { TicketRecord, TicketStore } from '../src/types.js';

const SECRET = '0123456789abcdef0123456789abcdef';
const APP_ID = 'ck-shop';
const FIXED_NOW = 1792330000_000;
const FIXED_NONCE = '0123456789abcdef0123456789abcdef';

interface CapturedRequest {
  url: string;
  init: RequestInit;
  bodyText: string;
}

function jsonResponse(body: unknown, status = 200, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json', ...headers },
  });
}

function captureFetch(response: Response | (() => Response | Promise<Response>)): {
  fetchImpl: typeof fetch;
  calls: CapturedRequest[];
} {
  const calls: CapturedRequest[] = [];
  const fetchImpl = (async (input: Parameters<typeof fetch>[0], init?: RequestInit) => {
    const bodyText =
      typeof init?.body === 'string'
        ? init.body
        : init?.body instanceof Uint8Array
          ? Buffer.from(init.body).toString('utf8')
          : String(init?.body ?? '');
    calls.push({ url: String(input), init: init ?? {}, bodyText });
    return typeof response === 'function' ? response() : response;
  }) as typeof fetch;
  return { fetchImpl, calls };
}

interface ClientHandle {
  client: CaptchaClient;
  store: MemoryTicketStore;
  clock: { now: number };
}

function createClient(
  overrides: Partial<ConstructorParameters<typeof CaptchaClient>[0]> = {},
  response: Response | (() => Response | Promise<Response>) = jsonResponse({
    code: 200,
    msg: 'OK',
    data: { id: 'ck-shop_abc', type: 'SLIDER' },
  }),
): ClientHandle & { calls: CapturedRequest[] } {
  const clock = { now: FIXED_NOW };
  const store = new MemoryTicketStore({ now: () => clock.now, warn: false, cleanupIntervalMillis: 0 });
  const { fetchImpl, calls } = captureFetch(response);
  const client = new CaptchaClient({
    serviceUrl: 'https://captcha.example.com',
    appId: APP_ID,
    appSecret: SECRET,
    ticketStore: store,
    fetch: fetchImpl,
    now: () => clock.now,
    nonceFactory: () => FIXED_NONCE,
    ...overrides,
  });
  return { client, store, clock, calls };
}

describe('CaptchaClient.challenge', () => {
  it('URL、请求头与签名符合契约（固定向量）', async () => {
    const { client, calls } = createClient();
    const res = await client.challenge('SLIDER');
    expect(res.code).toBe(200);
    expect(calls).toHaveLength(1);

    const call = calls[0]!;
    expect(call.url).toBe('https://captcha.example.com/v1/challenge');
    expect(call.init.method).toBe('POST');
    expect(call.bodyText).toBe('{"type":"SLIDER"}');

    const headers = call.init.headers as Record<string, string>;
    expect(headers['x-captcha-app-id']).toBe(APP_ID);
    expect(headers['x-captcha-timestamp']).toBe('1792330000');
    expect(headers['x-captcha-nonce']).toBe(FIXED_NONCE);
    expect(headers['x-captcha-signature']).toBe(
      'be5eac9a8d34fc8dcda24d13d139d4c15ddab7555441c6b701311e72249f2d55',
    );
    // 签名头为 64 位小写 hex
    expect(headers['x-captcha-signature']).toMatch(/^[0-9a-f]{64}$/);
    // 时间戳为秒级
    expect(headers['x-captcha-timestamp']).toBe(String(FIXED_NOW / 1000));
  });

  it('签名可被独立复算（原始 JSON 字节）', async () => {
    const { client, calls } = createClient();
    await client.challenge('SLIDER');
    const call = calls[0]!;
    const headers = call.init.headers as Record<string, string>;
    const expectedCanonical = buildCanonical({
      method: 'POST',
      path: '/v1/challenge',
      timestamp: headers['x-captcha-timestamp']!,
      nonce: headers['x-captcha-nonce']!,
      rawBody: Buffer.from(call.bodyText, 'utf8'),
    });
    expect(hmacSha256Hex(SECRET, expectedCanonical)).toBe(headers['x-captcha-signature']);
  });

  it('无 type 时发送空对象；clientIp 仅作为请求字段透传', async () => {
    const responses = [jsonResponse({ code: 200, msg: 'OK', data: {} }), jsonResponse({ code: 200, msg: 'OK', data: {} })];
    const { client, calls } = createClient({}, () => responses.shift()!);
    await client.challenge();
    await client.challenge('SLIDER', { clientIp: '1.2.3.4' });
    expect(calls[0]!.bodyText).toBe('{}');
    expect(calls[1]!.bodyText).toBe('{"type":"SLIDER","clientIp":"1.2.3.4"}');
  });

  it('serviceUrl 已带 /v1 时不重复拼接', async () => {
    const { client, calls } = createClient({ serviceUrl: 'https://captcha.example.com/v1' });
    await client.challenge('SLIDER');
    expect(calls[0]!.url).toBe('https://captcha.example.com/v1/challenge');
  });

  it('serviceUrl 末尾斜杠 / 子路径也能正确拼接', () => {
    expect(resolveServiceTarget('https://captcha.example.com/', '/v1/challenge').url).toBe(
      'https://captcha.example.com/v1/challenge',
    );
    expect(resolveServiceTarget('https://captcha.example.com/v1/', '/v1/verify').url).toBe(
      'https://captcha.example.com/v1/verify',
    );
    expect(resolveServiceTarget('https://captcha.example.com/api/v1', '/v1/challenge').url).toBe(
      'https://captcha.example.com/api/v1/challenge',
    );
  });

  it('业务失败（HTTP 200 + code 4000）抛 CaptchaClientError 且不重试', async () => {
    const { client, calls } = createClient(
      {},
      jsonResponse({ code: 4000, msg: 'challenge 已失效', data: null }),
    );
    await expect(client.challenge('SLIDER')).rejects.toMatchObject({
      name: 'CaptchaClientError',
      code: 4000,
      httpStatus: 200,
      message: 'challenge 已失效',
    });
    expect(calls).toHaveLength(1);
  });

  it('非 2xx（401/4010）映射为错误码与 httpStatus', async () => {
    const { client } = createClient(
      {},
      jsonResponse({ code: 4010, msg: '签名校验失败', data: null }, 401),
    );
    const error = (await client.challenge('SLIDER').catch((e: unknown) => e)) as CaptchaClientError;
    expect(error).toBeInstanceOf(CaptchaClientError);
    expect(error).toMatchObject({ code: 4010, httpStatus: 401, message: '签名校验失败' });
    expect(error.toJSON()).toEqual({
      name: 'CaptchaClientError',
      code: 4010,
      httpStatus: 401,
      message: '签名校验失败',
    });
  });

  it('非 2xx 且响应体不可解析时按 HTTP 状态兜底', async () => {
    const { client } = createClient({}, new Response('<html>bad gateway</html>', { status: 502 }));
    await expect(client.challenge()).rejects.toMatchObject({ code: 5000, httpStatus: 502 });
  });

  it('2xx 但响应体不是 JSON 对象时 fail-closed', async () => {
    const { client } = createClient({}, new Response('not-json', { status: 200 }));
    await expect(client.challenge()).rejects.toMatchObject({ code: 5000, httpStatus: 200 });
  });

  it('429 透传 Retry-After', async () => {
    const { client } = createClient(
      {},
      jsonResponse({ code: 4290, msg: '配额超限', data: null }, 429, { 'retry-after': '7' }),
    );
    const error = (await client.challenge().catch((e: unknown) => e)) as CaptchaClientError;
    expect(error.code).toBe(4290);
    expect(error.httpStatus).toBe(429);
    expect(error.retryAfterSeconds).toBe(7);
  });

  it('超时通过 AbortController 中止，不重试', async () => {
    let attempts = 0;
    const fetchImpl = ((_url: Parameters<typeof fetch>[0], init?: RequestInit) => {
      attempts += 1;
      return new Promise<Response>((_resolve, reject) => {
        init?.signal?.addEventListener('abort', () => {
          const error = new Error('aborted');
          error.name = 'AbortError';
          reject(error);
        });
      });
    }) as typeof fetch;
    const { client } = createClient({ timeoutMillis: 20, fetch: fetchImpl });
    const error = (await client.challenge().catch((e: unknown) => e)) as CaptchaClientError;
    expect(error).toBeInstanceOf(CaptchaClientError);
    expect(error.code).toBe(5000);
    expect(error.httpStatus).toBe(0);
    expect(error.message).toContain('超时');
    expect(attempts).toBe(1);
  });

  it('网络错误 fail-closed 为 5000', async () => {
    const fetchImpl = (async () => {
      throw new TypeError('fetch failed');
    }) as typeof fetch;
    const { client } = createClient({ fetch: fetchImpl });
    await expect(client.challenge()).rejects.toMatchObject({ code: 5000, httpStatus: 0 });
  });

  it('错误信息与序列化中不包含 secret', async () => {
    const { client } = createClient({}, jsonResponse({ code: 4010, msg: 'bad sign', data: null }, 401));
    const error = (await client.challenge().catch((e: unknown) => e)) as CaptchaClientError;
    expect(JSON.stringify(error)).not.toContain(SECRET);
    expect(error.message).not.toContain(SECRET);
  });
});

describe('CaptchaClient.verify', () => {
  it('只转发 id/data，成功返回服务端响应', async () => {
    const { client, calls } = createClient({}, jsonResponse({ code: 200, msg: 'OK', data: null }));
    const data = { trackList: [{ x: 1, y: 2, t: 3 }] };
    const res = await client.verify('ck-shop_abc123', data);
    expect(res.code).toBe(200);
    expect(calls[0]!.url).toBe('https://captcha.example.com/v1/verify');
    expect(calls[0]!.bodyText).toBe(JSON.stringify({ id: 'ck-shop_abc123', data }));
  });

  it('业务失败 4001 抛错（HTTP 200），不重试', async () => {
    const { client, calls } = createClient(
      {},
      jsonResponse({ code: 4001, msg: '轨迹校验失败', data: null }),
    );
    await expect(client.verify('ck-shop_abc', { trackList: [] })).rejects.toMatchObject({
      code: 4001,
      httpStatus: 200,
    });
    expect(calls).toHaveLength(1);
  });

  it('本地参数校验不发起请求', async () => {
    const { client, calls } = createClient();
    await expect(client.verify('bad id', {})).rejects.toMatchObject({ code: 403, httpStatus: 0 });
    await expect(client.verify('ck-shop_abc', null as unknown as object)).rejects.toMatchObject({
      code: 403,
    });
    expect(calls).toHaveLength(0);
  });
});

describe('CaptchaClient 参数校验', () => {
  it('appSecret < 32 字符启动失败且不泄露 secret', () => {
    expect(
      () =>
        new CaptchaClient({
          serviceUrl: 'https://captcha.example.com',
          appId: APP_ID,
          appSecret: 'short-secret',
          ticketStore: new MemoryTicketStore({ warn: false, cleanupIntervalMillis: 0 }),
        }),
    ).toThrow(/appSecret/);
    try {
      new CaptchaClient({
        serviceUrl: 'https://captcha.example.com',
        appId: APP_ID,
        appSecret: 'short-secret',
        ticketStore: new MemoryTicketStore({ warn: false, cleanupIntervalMillis: 0 }),
      });
    } catch (error) {
      expect(String((error as Error).message)).not.toContain('short-secret');
    }
  });

  it('非法 appId / serviceUrl / TTL 抛 TypeError', () => {
    const base = {
      serviceUrl: 'https://captcha.example.com',
      appId: APP_ID,
      appSecret: SECRET,
      ticketStore: new MemoryTicketStore({ warn: false, cleanupIntervalMillis: 0 }),
    };
    expect(() => new CaptchaClient({ ...base, appId: 'CK' })).toThrow(TypeError);
    expect(() => new CaptchaClient({ ...base, serviceUrl: 'ftp://x' })).toThrow(TypeError);
    expect(() => new CaptchaClient({ ...base, timeoutMillis: -1 })).toThrow(TypeError);
    expect(() => new CaptchaClient({ ...base, ticketTtlSeconds: 0 })).toThrow(TypeError);
  });

  it('非回环 http serviceUrl 拒绝启动，回环地址允许本地开发', () => {
    const base = {
      appId: APP_ID,
      appSecret: SECRET,
      ticketStore: new MemoryTicketStore({ warn: false, cleanupIntervalMillis: 0 }),
    };
    expect(() => new CaptchaClient({ ...base, serviceUrl: 'http://captcha.example.com' })).toThrow(
      /https/,
    );
    expect(() => new CaptchaClient({ ...base, serviceUrl: 'http://127.0.0.1:8088' })).not.toThrow();
  });
});

describe('ticket 生命周期（client 集成 MemoryTicketStore）', () => {
  it('issueTicket 生成 43 字符票据并写入正确 key/记录', async () => {
    const { client, store, clock } = createClient();
    const ticket = await client.issueTicket({ ip: '::ffff:1.2.3.4', userAgent: 'Mozilla/5.0' });
    expect(ticket).toMatch(/^[A-Za-z0-9_-]{43}$/);
    expect(client.ticketKey(ticket)).toBe(`captcha:ticket:ck-shop:${ticket}`);
    const record = await store.consume(client.ticketKey(ticket));
    expect(record).toEqual({
      ip: '1.2.3.4',
      uaHash: '1066b48224bb188ceb955605f4fcff98893be2688d7e965afb04d36d17e7f0d7',
      createdAt: clock.now,
    });
  });

  it('一次性消费 + 重放/UA/IP 校验', async () => {
    const { client } = createClient();
    const ticket = await client.issueTicket({ ip: '1.2.3.4', userAgent: 'UA' });
    expect(await client.consumeTicket(ticket, { ip: '1.2.3.4', userAgent: 'UA' })).toBe(true);
    expect(await client.consumeTicket(ticket, { ip: '1.2.3.4', userAgent: 'UA' })).toBe(false);
  });

  it('UA 不匹配时失败且票据已被烧毁（防重放）', async () => {
    const { client } = createClient();
    const ticket = await client.issueTicket({ ip: '1.2.3.4', userAgent: 'UA-A' });
    expect(await client.consumeTicket(ticket, { ip: '1.2.3.4', userAgent: 'UA-B' })).toBe(false);
    expect(await client.consumeTicket(ticket, { ip: '1.2.3.4', userAgent: 'UA-A' })).toBe(false);
  });

  it('IP 不匹配时失败', async () => {
    const { client } = createClient();
    const ticket = await client.issueTicket({ ip: '1.2.3.4', userAgent: 'UA' });
    expect(await client.consumeTicket(ticket, { ip: '5.6.7.8', userAgent: 'UA' })).toBe(false);
  });

  it('ticketBindUa=false 时忽略 UA', async () => {
    const { client } = createClient({ ticketBindUa: false });
    const ticket = await client.issueTicket({ ip: '1.2.3.4', userAgent: 'UA-A' });
    expect(await client.consumeTicket(ticket, { ip: '1.2.3.4', userAgent: 'UA-B' })).toBe(true);
  });

  it('超过 TTL 后票据失效', async () => {
    const { client, clock } = createClient({ ticketTtlSeconds: 120 });
    const ticket = await client.issueTicket({ ip: '1.2.3.4', userAgent: 'UA' });
    clock.now += 120_000;
    expect(await client.consumeTicket(ticket, { ip: '1.2.3.4', userAgent: 'UA' })).toBe(false);
  });

  it('非法格式 ticket 直接 false，不访问 store', async () => {
    const consume = vi.fn();
    const store: TicketStore = {
      kind: 'spy',
      save: vi.fn(),
      consume,
    };
    const { client } = createClient({ ticketStore: store });
    expect(await client.consumeTicket('../etc/passwd', {})).toBe(false);
    expect(await client.consumeTicket('', {})).toBe(false);
    expect(consume).not.toHaveBeenCalled();
  });

  it('store 异常时 issue/consume 抛 5000（fail-closed）', async () => {
    const brokenStore: TicketStore = {
      kind: 'broken',
      save: async () => {
        throw new Error('redis down');
      },
      consume: async () => {
        throw new Error('redis down');
      },
    };
    const { client } = createClient({ ticketStore: brokenStore });
    const ticket = 'a'.repeat(43);
    await expect(client.issueTicket({})).rejects.toMatchObject({ code: 5000, httpStatus: 0 });
    await expect(client.consumeTicket(ticket, {})).rejects.toMatchObject({ code: 5000, httpStatus: 0 });
  });
});

describe('MemoryTicketStore', () => {
  it('构造时打印一次 warning，可关闭', () => {
    const warn = vi.fn();
    const first = new MemoryTicketStore({ warn: true, logger: { warn }, cleanupIntervalMillis: 0 });
    expect(warn).toHaveBeenCalledTimes(1);
    expect(String(warn.mock.calls[0]![0])).toContain('仅适用');
    new MemoryTicketStore({ warn: true, logger: { warn }, cleanupIntervalMillis: 0 });
    // 进程内只打印一次
    expect(warn).toHaveBeenCalledTimes(1);
    void first.close();
  });

  it('先删除后校验过期（消费即失效）', async () => {
    const clock = { now: 1000 };
    const store = new MemoryTicketStore({ now: () => clock.now, warn: false, cleanupIntervalMillis: 0 });
    const record: TicketRecord = { ip: '1.1.1.1', uaHash: 'h', createdAt: clock.now };
    await store.save('k', record, 10);
    clock.now += 10_000;
    expect(await store.consume('k')).toBeNull();
    expect(await store.consume('k')).toBeNull();
    expect(store.size).toBe(0);
  });

  it('TTL 必须为正数', async () => {
    const store = new MemoryTicketStore({ warn: false, cleanupIntervalMillis: 0 });
    await expect(store.save('k', { ip: '', uaHash: '', createdAt: 0 }, 0)).rejects.toBeInstanceOf(
      RangeError,
    );
  });
});
