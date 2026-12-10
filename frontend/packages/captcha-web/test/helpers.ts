import { clearTacResourceCache } from '../src/loader.js';

/** 最小 fake TAC：行为由测试通过 `FakeTAC.behavior` 决定。 */
export class FakeTAC {
  static instances: FakeTAC[] = [];
  static behavior: ((tac: FakeTAC) => void) | null = null;
  static configPatches: Array<(config: Record<string, unknown>) => void> = [];

  config: Record<string, unknown> & {
    addRequestChain?: (chain: Record<string, unknown>) => void;
    __chains?: Array<{ preRequest?: (...args: unknown[]) => unknown }>;
  };
  style: unknown;
  initCount = 0;
  reloadCount = 0;
  destroyCount = 0;

  constructor(config: Record<string, unknown>, style?: unknown) {
    this.config = config as FakeTAC['config'];
    for (const patch of FakeTAC.configPatches) {
      patch(this.config);
    }
    if (typeof this.config.addRequestChain !== 'function') {
      this.config.addRequestChain = (chain: Record<string, unknown>) => {
        this.config.__chains = this.config.__chains ?? [];
        this.config.__chains.push(chain);
      };
    }
    this.style = style;
    FakeTAC.instances.push(this);
  }

  init(): this {
    this.initCount += 1;
    FakeTAC.behavior?.(this);
    return this;
  }

  reloadCaptcha(): void {
    this.reloadCount += 1;
  }

  destroyWindow(): void {
    this.destroyCount += 1;
  }
}

export function resetDom(): void {
  clearTacResourceCache();
  FakeTAC.instances.length = 0;
  FakeTAC.behavior = null;
  FakeTAC.configPatches = [];
  delete (window as unknown as { TAC?: unknown }).TAC;
  delete (window as unknown as { loadTAC?: unknown }).loadTAC;
  delete (window as unknown as { initTAC?: unknown }).initTAC;
  document.body.innerHTML = '';
}

export function successOnInit(ticket = 'ticket-abc'): void {
  FakeTAC.behavior = (tac) => {
    queueMicrotask(() => {
      (tac.config.validSuccess as (...args: unknown[]) => void)(
        { code: 200, msg: 'OK', data: { ticket } },
        undefined,
        tac,
      );
    });
  };
}

export function failOnInit(): void {
  FakeTAC.behavior = (tac) => {
    queueMicrotask(() => {
      (tac.config.validFail as (...args: unknown[]) => void)(
        { code: 4001, msg: '轨迹校验失败', data: null },
        undefined,
        tac,
      );
    });
  };
}

export function closeOnInit(): void {
  FakeTAC.behavior = (tac) => {
    queueMicrotask(() => {
      (tac.config.btnCloseFun as (...args: unknown[]) => void)(null, tac);
    });
  };
}

/** 等待微任务与定时器队列清空。 */
export function flush(times = 3): Promise<void> {
  let chain = Promise.resolve();
  for (let i = 0; i < times; i += 1) {
    chain = chain.then(() => new Promise<void>((resolve) => setTimeout(resolve, 0)));
  }
  return chain;
}
