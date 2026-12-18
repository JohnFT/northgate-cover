package com.northgate.insurance.identity.internal.domain.enums;

/**
 * Controlled reasons for revoking an authentication session. The enum name is
 * persisted, so constants must not be renamed; the database restricts the
 * accepted values.
 */
public enum SessionRevocationReason {

    /** The session owner ended the session. */
    USER_LOGOUT,

    /** The owner's password changed; every session is invalidated. */
    PASSWORD_CHANGED,

    /** The owner's account was deactivated. */
    USER_DEACTIVATED,

    /** The owner's credentials were locked. */
    CREDENTIALS_LOCKED,

    /** A refresh token already consumed by a rotation was presented again. */
    REFRESH_TOKEN_REUSE,

    /** An authorized administrator revoked the session. */
    ADMINISTRATIVE_REVOCATION
}
