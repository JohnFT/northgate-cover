/**
 * Contracts between the Angular app and the BFF (/api/auth/*). The Angular
 * app imports these types; they never contain tokens.
 */

/** The signed-in user. Permissions are UI hints: the backend authorizes every call. */
export interface CurrentUser {
  readonly userId: string;
  readonly username: string;
  readonly firstName: string;
  readonly lastName: string;
  readonly fullName: string;
  readonly roles: readonly string[];
  readonly permissions: readonly string[];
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
  readonly username: string;
  readonly password: string;
}
