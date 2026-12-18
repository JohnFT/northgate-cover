import type { ApiVersion } from '@shared/contracts/common.contract';

/** The signed-in caller: the session's access token and the request's correlation id. */
export interface Caller {
  readonly accessToken: string;
  readonly correlationId: string;
  /** X-API-Version of the request (v1 when omitted). */
  readonly apiVersion?: ApiVersion;
}
