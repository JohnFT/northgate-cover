package com.northgate.insurance.identity.internal.adapter.in.web.dto.requests;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(

        @Schema(description = "Username or email address.")
        @NotBlank @Size(max = 254) String username,

        @NotBlank @Size(max = 128) String password

) {

    @Override
    public String toString() {

        return "LoginRequest[PROTECTED]";
    }
}