import type { CurrentUser } from '../../shared/contracts/session.contract';

/** A signed-in browser, as the BFF keeps it. Never sent to the browser. */
export interface Session {
  readonly id: string;
  readonly user: CurrentUser;
  readonly accessToken: string;
  readonly accessTokenExpiresAt: number;
  /** Value of the backend's northgate_refresh cookie. */
  readonly refreshToken: string;
  readonly expiresAt: number;
}
