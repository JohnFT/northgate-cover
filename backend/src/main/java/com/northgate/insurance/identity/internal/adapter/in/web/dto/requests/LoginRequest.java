package com.northgate.insurance.identity.internal.adapter.in.web.dto.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(

        @NotBlank @Size(max = 100) String username,

        @NotBlank @Size(max = 128) String password

) {

    @Override
    public String toString() {

        return "LoginRequest[PROTECTED]";
    }
}