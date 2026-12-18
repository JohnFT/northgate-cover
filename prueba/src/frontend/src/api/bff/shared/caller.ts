/** The signed-in caller: the session's access token and the request's correlation id. */
import type { BackendName } from '@shared/contracts/session.contract';

export interface Caller {
  readonly accessToken: string;
  readonly correlationId: string;
  /** Backend of the caller's session; the default one when omitted. */
  readonly backend?: BackendName;
}
