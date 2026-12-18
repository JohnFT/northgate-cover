/**
 * Contracts of user administration (/api/users). The Angular app imports
 * these types and lists.
 */

/** Backend roles (identity/api/models/Role.java). */
export const ROLES = ['AGENT', 'RISK_ANALYST', 'ADMIN'] as const;
export type Role = (typeof ROLES)[number];

/** Kinds of identification document (user/api/models/DocumentType.java). */
export const DOCUMENT_TYPES = ['CC', 'CE', 'TI', 'PASSPORT'] as const;
export type DocumentType = (typeof DOCUMENT_TYPES)[number];

/** A role and the permissions it grants. Response of GET /api/users/roles. */
export interface RoleView {
  readonly role: Role;
  readonly permissions: readonly string[];
}

/** Sign-in names: letters, digits, dot, hyphen or underscore. */
export const USERNAME_PATTERN = /^[A-Za-z0-9._-]{3,100}$/;
/** Document numbers: letters, digits and hyphens. */
export const ID_NUMBER_PATTERN = /^[A-Za-z0-9-]{4,50}$/;

/**
 * Body of POST /api/users: one role. The document number is also the
 * initial password: the user signs in with it once and must choose a password.
 */
export interface CreateUserRequest {
  readonly username: string;
  readonly email: string;
  readonly firstName: string;
  readonly lastName: string;
  readonly idType: DocumentType;
  readonly idNumber: string;
  readonly role: Role;
}

/** Response of POST /api/users. */
export interface CreatedUserView {
  readonly userId: string;
  readonly username: string;
  readonly email: string;
  readonly role: Role;
  /** Until when the document number signs the user in (ISO instant). */
  readonly initialPasswordExpiresAt: string;
}
