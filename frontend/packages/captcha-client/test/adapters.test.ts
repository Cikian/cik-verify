import { Readable } from 'node:stream';
import { describe, expect, it, vi } from 'vitest';
import {
  createExpressRouter,
  createH3Handlers,
  createNodeHandler,
  type H3EventLike,
  type H3ModuleLike,
  type NodeRequestLike,
  type NodeResponseLike,
} from '../src/adapters/index.js';
import { CaptchaClientError } from '../src/errors.js';
import type { BaseCaptchaClient, ChallengeData } from '../src/types.js';

interface FakeClientCalls {
  challenge: Array<{ type?: string; options?: unknown }>;
  verify: Array<{ id: string; data: unknown }>;
  issue: Array<{ ip?: string; userAgent?: string }>;
}

function createFakeClient(
  behavior: {
    failVerify?: CaptchaClientError;
    failChallenge?: CaptchaClientError;
    issue?: () => Promise<string>;
    verifyData?: unknown;
  } = {},
): { client: BaseCaptchaClient; calls: FakeClientCalls } {
  const calls: FakeClientCalls = { challenge: [], verify: [], issue: [] };
  const client: BaseCaptchaClient = {
    challenge: vi.fn(async (type?: string, options?: { clientIp?: string }) => {
      calls.challenge.push({ type, options });
      if (behavior.failChallenge) {
        throw behavior.failChallenge;
      }
      return {
        code: 200,
        msg: 'OK',
        data: { id: 'ck-shop_abc', type: type ?? 'SLIDER' } as ChallengeData,
      };
    }),
    verify: vi.fn(async (id: string, data: unknown) => {
      calls.verify.push({ id, data });
      if (behavior.failVerify) {
        throw behavior.failVerify;
      }
      return { code: 200 as const, msg: 'OK', data: null };
    }),
    issueTicket: vi.fn(async (context?: { ip?: string; userAgent?: string }) => {
      calls.issue.push(context ?? {});
      return behavior.issue ? behavior.issue() : 'T'.repeat(43);
    }),
  };
  return { client, calls };
}

function createMockResponse(): {
  res: NodeResponseLike;
  state: { statusCode: number; headers: Record<string, string | number>; body: unknown };
} {
  const state: { statusCode: number; headers: Record<string, string | number>; body: unknown } = {
    statusCode: 200,
    headers: {},
    body: undefined,
  };
  const res: NodeResponseLike = {
    get statusCode() {
      return state.statusCode;
    },
    set statusCode(value: number) {
      state.statusCode = value;
    },
    setHeader(name: string, value: string | number) {
      state.headers[name.toLowerCase()] = value;
    },
    end(chunk?: string) {
      state.body = chunk ? JSON.parse(chunk) : undefined;
    },
  };
  return { res, state };
}

interface MockNodeRequestOptions {
  method?: string;
  url?: string;
  body?: string;
  headers?: Record<string, string>;
  remoteAddress?: string;
}

function createNodeRequest(options: MockNodeRequestOptions = {}): NodeRequestLike {
  const body = options.body === undefined ? [] : [Buffer.from(options.body, 'utf8')];
  const stream = Readable.from(body);
  return Object.assign(stream, {
    method: options.method ?? 'POST',
    url: options.url ?? '/api/captcha/challenge',
    headers: options.headers ?? { 'user-agent': 'UA-1' },
    socket: { remoteAddress: options.remoteAddress ?? '1.2.3.4' },
  }) as unknown as NodeRequestLike;
}

describe('Express 适配器', () => {
  it('challenge：只转发 type，clientIp 来自请求（不信任 body）', async () => {
    const { client, calls } = createFakeClient();
    const router = createExpressRouter({ client });
    const { res, state } = createMockResponse();
    await router.challenge(
      {
        method: 'POST',
        ip: '1.2.3.4',
        headers: { 'user-agent': 'UA-1' },
        body: { type: 'SLIDER', clientIp: '9.9.9.9', foo: 'bar' },
      } as never,
      res as never,
    );
    expect(calls.challenge).toEqual([{ type: 'SLIDER', options: { clientIp: '1.2.3.4' } }]);
    expect(state.statusCode).toBe(200);
    expect(state.body).toMatchObject({ code: 200, msg: 'OK' });
    expect(state.headers['cache-control']).toBe('no-store');
  });

  it('verify 成功：只转发 id/data，签发 ticket', async () => {
    const { client, calls } = createFakeClient();
    const router = createExpressRouter({ client });
    const { res, state } = createMockResponse();
    const data = { trackList: [{ x: 1, y: 2, t: 3 }] };
    await router.verify(
      {
        method: 'POST',
        ip: '1.2.3.4',
        headers: { 'user-agent': 'UA-1' },
        body: { id: 'ck-shop_abc', data, extra: 'ignored' },
      } as never,
      res as never,
    );
    expect(calls.verify).toEqual([{ id: 'ck-shop_abc', data }]);
    expect(calls.issue).toEqual([{ ip: '1.2.3.4', userAgent: 'UA-1' }]);
    expect(state.statusCode).toBe(200);
    expect(state.body).toEqual({ code: 200, msg: 'OK', data: { ticket: 'T'.repeat(43) } });
  });

  it('verify 失败透传业务码（4001 → HTTP 200）', async () => {
    const { client } = createFakeClient({
      failVerify: new CaptchaClientError('轨迹校验失败', { code: 4001, httpStatus: 200 }),
    });
    const router = createExpressRouter({ client });
    const { res, state } = createMockResponse();
    await router.verify(
      { method: 'POST', body: { id: 'ck-shop_abc', data: { trackList: [] } } } as never,
      res as never,
    );
    expect(state.statusCode).toBe(200);
    expect(state.body).toEqual({ code: 4001, msg: '轨迹校验失败', data: null });
  });

  it('非法参数返回 HTTP 400 / code 403', async () => {
    const { client } = createFakeClient();
    const router = createExpressRouter({ client });
    const { res, state } = createMockResponse();
    await router.verify({ method: 'POST', body: { id: 'bad id', data: {} } } as never, res as never);
    expect(state.statusCode).toBe(400);
    expect(state.body).toMatchObject({ code: 403 });
  });

  it('非 POST 返回 405 且带 Allow 头', async () => {
    const { client } = createFakeClient();
    const router = createExpressRouter({ client });
    const { res, state } = createMockResponse();
    await router.challenge({ method: 'GET' } as never, res as never);
    expect(state.statusCode).toBe(405);
    expect(state.headers.allow).toBe('POST');
    expect(state.body).toMatchObject({ code: 403 });
  });

  it('未预期异常返回通用 5000，不泄露内部信息，并触发 onError', async () => {
    const onError = vi.fn();
    const client: BaseCaptchaClient = {
      challenge: async () => {
        throw new Error('boom: internal detail with secret-like data');
      },
      verify: async () => ({ code: 200, msg: 'OK', data: null }),
      issueTicket: async () => 'x',
    };
    const router = createExpressRouter({ client, onError });
    const { res, state } = createMockResponse();
    await router.challenge({ method: 'POST', body: {} } as never, res as never);
    expect(state.statusCode).toBe(500);
    expect(state.body).toEqual({ code: 5000, msg: '验证码服务异常', data: null });
    expect(JSON.stringify(state.body)).not.toContain('internal detail');
    expect(onError).toHaveBeenCalledTimes(1);
  });

  it('429 透传 Retry-After', async () => {
    const client: BaseCaptchaClient = {
      challenge: async () => {
        throw new CaptchaClientError('配额超限', {
          code: 4290,
          httpStatus: 429,
          retryAfterSeconds: 9,
        });
      },
      verify: async () => ({ code: 200, msg: 'OK', data: null }),
      issueTicket: async () => 'x',
    };
    const router = createExpressRouter({ client });
    const { res, state } = createMockResponse();
    await router.challenge({ method: 'POST', body: {} } as never, res as never);
    expect(state.statusCode).toBe(429);
    expect(state.headers['retry-after']).toBe('9');
  });
});

describe('原生 Node 适配器', () => {
  it('challenge 成功（读流 + IP/UA）', async () => {
    const { client, calls } = createFakeClient();
    const handler = createNodeHandler({ client });
    const req = createNodeRequest({ body: '{"type":"ROTATE","junk":1}' });
    const { res, state } = createMockResponse();
    await handler(req, res);
    expect(calls.challenge).toEqual([{ type: 'ROTATE', options: { clientIp: '1.2.3.4' } }]);
    expect(state.statusCode).toBe(200);
    expect(state.body).toMatchObject({ code: 200, data: { id: 'ck-shop_abc' } });
  });

  it('verify 成功签发 ticket', async () => {
    const { client, calls } = createFakeClient();
    const handler = createNodeHandler({ client });
    const req = createNodeRequest({
      url: '/api/captcha/verify',
      body: JSON.stringify({ id: 'ck-shop_abc', data: { trackList: [] }, extra: 'x' }),
    });
    const { res, state } = createMockResponse();
    await handler(req, res);
    expect(calls.verify).toEqual([{ id: 'ck-shop_abc', data: { trackList: [] } }]);
    expect(state.body).toEqual({ code: 200, msg: 'OK', data: { ticket: 'T'.repeat(43) } });
  });

  it('路径不匹配返回 404；非 POST 返回 405', async () => {
    const { client } = createFakeClient();
    const handler = createNodeHandler({ client });
    const miss = createNodeRequest({ url: '/other' });
    const missRes = createMockResponse();
    await handler(miss, missRes.res);
    expect(missRes.state.statusCode).toBe(404);

    const getReq = createNodeRequest({ method: 'GET' });
    const getRes = createMockResponse();
    await handler(getReq, getRes.res);
    expect(getRes.state.statusCode).toBe(405);
  });

  it('请求体超过 256 KB 时拒绝（HTTP 400 / code 403）', async () => {
    const { client } = createFakeClient();
    const handler = createNodeHandler({ client });
    const bigBody = JSON.stringify({ type: 'SLIDER', padding: 'x'.repeat(300 * 1024) });
    const req = createNodeRequest({ body: bigBody });
    const { res, state } = createMockResponse();
    await handler(req, res);
    expect(state.statusCode).toBe(400);
    expect(state.body).toMatchObject({ code: 403 });
  });

  it('非法 JSON 返回 403，不调用 client', async () => {
    const { client, calls } = createFakeClient();
    const handler = createNodeHandler({ client });
    const req = createNodeRequest({ body: '{not json' });
    const { res, state } = createMockResponse();
    await handler(req, res);
    expect(state.statusCode).toBe(400);
    expect(calls.challenge).toHaveLength(0);
  });
});

describe('h3 / Nitro 适配器', () => {
  it('注入 h3 模块时使用其 readBody/getRequestIP/setResponseStatus', async () => {
    const { client, calls } = createFakeClient();
    const setResponseStatus = vi.fn();
    const h3: H3ModuleLike = {
      readBody: vi.fn(async () => ({ type: 'CONCAT' })),
      setResponseStatus,
      getRequestIP: () => '10.0.0.1',
      getHeader: () => 'UA-H3',
      setHeader: vi.fn(),
    };
    const handlers = createH3Handlers({ client, h3 });
    const payload = await handlers.challengeHandler({} as H3EventLike);
    expect(calls.challenge).toEqual([{ type: 'CONCAT', options: { clientIp: '10.0.0.1' } }]);
    expect(setResponseStatus).toHaveBeenCalledWith({}, 200);
    expect(payload).toMatchObject({ code: 200 });
  });

  it('verify 成功返回 ticket', async () => {
    const { client } = createFakeClient();
    const h3: H3ModuleLike = {
      readBody: async () => ({ id: 'ck-shop_abc', data: { trackList: [] } }),
      setResponseStatus: vi.fn(),
      getRequestIP: () => '10.0.0.1',
      getHeader: () => 'UA-H3',
    };
    const handlers = createH3Handlers({ client, h3 });
    const payload = await handlers.verifyHandler({} as H3EventLike);
    expect(payload).toEqual({ code: 200, msg: 'OK', data: { ticket: 'T'.repeat(43) } });
  });

  it('未注入 h3 时回退到 event.node.req/res', async () => {
    const { client, calls } = createFakeClient();
    const handlers = createH3Handlers({ client });
    const req = createNodeRequest({ body: '{"type":"SLIDER"}' });
    const { res, state } = createMockResponse();
    const event: H3EventLike = { node: { req, res } };
    const payload = await handlers.challengeHandler(event);
    expect(calls.challenge).toEqual([{ type: 'SLIDER', options: { clientIp: '1.2.3.4' } }]);
    expect(state.statusCode).toBe(200);
    expect(state.headers['cache-control']).toBe('no-store');
    expect(payload).toMatchObject({ code: 200 });
  });

  it('失败按错误码映射状态（4001 → 200）', async () => {
    const { client } = createFakeClient({
      failVerify: new CaptchaClientError('轨迹校验失败', { code: 4001, httpStatus: 200 }),
    });
    const h3: H3ModuleLike = {
      readBody: async () => ({ id: 'ck-shop_abc', data: { trackList: [] } }),
      setResponseStatus: vi.fn(),
    };
    const handlers = createH3Handlers({ client, h3 });
    const payload = await handlers.verifyHandler({} as H3EventLike);
    expect(payload).toEqual({ code: 4001, msg: '轨迹校验失败', data: null });
    expect(h3.setResponseStatus).toHaveBeenCalledWith({}, 200);
  });

  it('challenge 失败 4010 → 401', async () => {
    const { client } = createFakeClient({
      failChallenge: new CaptchaClientError('签名校验失败', { code: 4010, httpStatus: 401 }),
    });
    const h3: H3ModuleLike = { readBody: async () => ({}), setResponseStatus: vi.fn() };
    const handlers = createH3Handlers({ client, h3 });
    const payload = await handlers.challengeHandler({} as H3EventLike);
    expect(payload).toMatchObject({ code: 4010 });
    expect(h3.setResponseStatus).toHaveBeenCalledWith({}, 401);
  });
});
