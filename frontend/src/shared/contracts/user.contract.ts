/**
 * Contracts of user administration (/api/users). The Angular app imports
 * these types and lists.
 */

/** Backend roles (identity/api/models/Role.java). */
export const ROLES = ['AGENT', 'RISK_ANALYST', 'ADMIN'] as const;
export type Role = (typeof ROLES)[number];

/** A role and the permissions it grants. Response of GET /api/users/roles. */
export interface RoleView {
  readonly role: Role;
  readonly permissions: readonly string[];
}

/** Sign-in names: letters, digits, dot, hyphen or underscore. */
export const USERNAME_PATTERN = /^[A-Za-z0-9._-]{3,100}$/;
/** Identification numbers: letters, digits and hyphens. */
export const ID_NUMBER_PATTERN = /^[A-Za-z0-9-]{4,50}$/;

/**
 * Body of POST /api/users. The identification number is also the initial
 * password: the user signs in with it once and must choose a password.
 */
export interface CreateUserRequest {
  readonly username: string;
  readonly email: string;
  readonly firstName: string;
  readonly lastName: string;
  readonly idNumber: string;
  readonly roles: readonly Role[];
  readonly reason: string;
}

/** Response of POST /api/users. */
export interface CreatedUserView {
  readonly userId: string;
  readonly username: string;
  readonly email: string;
  readonly roles: readonly Role[];
  /** Until when the identification number signs the user in (ISO instant). */
  readonly initialPasswordExpiresAt: string;
}
