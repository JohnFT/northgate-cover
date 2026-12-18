package com.northgate.insurance.identity.internal.adapter.in.web.dto.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(

        @NotBlank @Size(max = 128) String currentPassword,

        @NotBlank @Size(max = 128) String newPassword

) {

    @Override
    public String toString() {

        return "ChangePasswordRequest[PROTECTED]";
    }
}