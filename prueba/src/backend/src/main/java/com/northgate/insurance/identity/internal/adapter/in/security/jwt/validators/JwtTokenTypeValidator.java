package com.northgate.insurance.identity.internal.adapter.in.security.jwt.validators;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;

import com.northgate.insurance.identity.internal.adapter.security.jwt.JwtClaims;

public class JwtTokenTypeValidator
        implements OAuth2TokenValidator<Jwt> {

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {

        var headers = jwt.getHeaders();

        var algorithm = headers.get("alg");
        var tokenType = headers.get(
                JwtClaims.TOKEN_TYPE_HEADER);

        if (!MacAlgorithm.HS256.getName()
                .equals(algorithm)) {

            return failure(
                    "Invalid token signature algorithm");
        }

        if (!JwtClaims.ACCESS_TOKEN_TYPE
                .equals(tokenType)) {

            return failure(
                    "Invalid token type");
        }

        return OAuth2TokenValidatorResult.success();
    }

    private OAuth2TokenValidatorResult failure(
            String description) {

        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error(
                        "invalid_token",
                        description,
                        null));
    }
}