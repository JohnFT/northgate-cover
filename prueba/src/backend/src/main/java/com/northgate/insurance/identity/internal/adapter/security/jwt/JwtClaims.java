package com.northgate.insurance.identity.internal.adapter.security.jwt;

public final class JwtClaims {

    public static final String ISSUER = "iss";

    public static final String SUBJECT = "sub";

    public static final String AUDIENCE = "aud";

    public static final String SESSION_ID = "sid";

    public static final String TOKEN_ID = "jti";

    public static final String ISSUED_AT = "iat";

    public static final String EXPIRES_AT = "exp";

    public static final String NOT_BEFORE = "nbf";

    public static final String TOKEN_TYPE_HEADER = "typ";

    public static final String ACCESS_TOKEN_TYPE = "at+jwt";

    private JwtClaims() {
        // Utility class
    }
}