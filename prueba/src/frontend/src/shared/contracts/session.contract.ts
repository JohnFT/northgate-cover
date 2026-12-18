/**
 * Contracts between the Angular app and the BFF (/api/auth/*). The Angular
 * app imports these types; they never contain tokens.
 */

/** The signed-in user. Permissions are UI hints: the backend authorizes every call. */
/**
 * The two Spring backends with the same API: the main one (hexagonal,
 * event-sourced) and the simple one (n-layer). Chosen at sign-in.
 */
export type BackendName = 'current' | 'simple';

export const BACKEND_NAMES: readonly BackendName[] = ['current', 'simple'];

export interface CurrentUser {
  /** Backend this session signed in to; every call of the session goes there. */
  readonly backend: BackendName;
  readonly userId: string;
  readonly username: string;
  /** Lower-cased; null for users created before emails existed. */
  readonly email: string | null;
  readonly firstName: string;
  readonly lastName: string;
  readonly fullName: string;
  readonly roles: readonly string[];
  readonly permissions: readonly string[];
  /**
   * Signed in with a temporary password: the app must send the user to
   * change it. Until then the backend refuses everything else (403
   * PASSWORD_CHANGE_REQUIRED).
   */
  readonly passwordChangeRequired: boolean;
}

/** Response of POST /api/auth/login and GET /api/auth/session. */
export interface SessionView {
  readonly user: CurrentUser;
  readonly sessionExpiresAt: string;
}

/**
 * Body of POST /api/auth/change-password. On success every session of the
 * user ends, this one included: the user signs in again.
 */
export interface ChangePasswordRequest {
  readonly currentPassword: string;
  readonly newPassword: string;
}

/** Body of POST /api/auth/login. */
export interface LoginRequest {
  /** Username or email address. */
  readonly username: string;
  readonly password: string;
  /** Backend to sign in to; the BFF default (BFF_DEFAULT_BACKEND) when omitted. */
  readonly backend?: BackendName;
}

/**
 * Body of POST /api/auth/forgot-password. The answer is always the same
 * (202), whether or not the account exists. If it does and has an email, a
 * temporary password is sent there: it works for 30 minutes and must be
 * changed right after signing in with it. The current password keeps working
 * until then.
 */
export interface ForgotPasswordRequest {
  /** Username or email address. */
  readonly login: string;
}
