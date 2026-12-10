/**
 * @cikian/captcha-client —— CikVerify Node SDK。
 *
 * 契约：docs/接口文档/服务接口文档-v1.md（HMAC / 错误码）与 docs/接口文档/SDK契约文档-v1.md（SDK 行为）。
 */

export {
  CaptchaClient,
  APP_ID_PATTERN,
  DEFAULT_TICKET_KEY_PREFIX,
  DEFAULT_TICKET_TTL_SECONDS,
  DEFAULT_TIMEOUT_MILLIS,
  NONCE_PATTERN,
  SERVICE_ENDPOINTS,
  TICKET_PATTERN,
  normalizeIp,
  resolveServiceTarget,
} from './client.js';

export {
  buildCanonical,
  createNonce,
  createTicketValue,
  hashUserAgent,
  hmacSha256Hex,
  pathWithSortedQuery,
  sha256Hex,
  signCanonical,
} from './canonical.js';
export type { CanonicalRequestInput, RawBody } from './canonical.js';

export {
  CaptchaClientError,
  CaptchaErrorCode,
  fallbackCodeForHttpStatus,
  httpStatusForCode,
  isCaptchaClientError,
  sanitizeErrorMessage,
} from './errors.js';
export type { CaptchaClientErrorInit, CaptchaErrorCodeValue } from './errors.js';

export { CONSUME_TICKET_LUA, MemoryTicketStore, RedisTicketStore } from './ticket/index.js';
export type {
  MemoryTicketStoreOptions,
  RedisLike,
  RedisTicketStoreOptions,
} from './ticket/index.js';

export {
  createExpressRouter,
  createH3Handlers,
  createNodeHandler,
  DEFAULT_CHALLENGE_PATH,
  DEFAULT_MAX_BODY_BYTES,
  DEFAULT_VERIFY_PATH,
} from './adapters/index.js';
export type {
  AdapterRequestContext,
  ExpressAdapterOptions,
  ExpressMiddleware,
  ExpressNextFunction,
  ExpressOptions,
  ExpressRequestLike,
  ExpressResponseLike,
  ExpressRouter,
  H3EventLike,
  H3Handler,
  H3Handlers,
  H3HandlersOptions,
  H3ModuleLike,
  NodeHandler,
  NodeHandlerOptions,
  NodeRequestLike,
  NodeResponseLike,
  ResolvedPaths,
} from './adapters/index.js';

export type {
  AdapterBaseOptions,
  ApiResponse,
  BaseCaptchaClient,
  CaptchaClientOptions,
  CaptchaType,
  ChallengeCallOptions,
  ChallengeData,
  TicketContext,
  TicketRecord,
  TicketStore,
} from './types.js';
