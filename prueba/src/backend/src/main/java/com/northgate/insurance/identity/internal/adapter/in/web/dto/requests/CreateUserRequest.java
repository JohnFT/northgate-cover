package com.northgate.insurance.identity.internal.adapter.in.web.dto.requests;

import java.util.Set;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.user.api.models.DocumentType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(

        @Schema(description = "Sign-in name: letters, digits, dot, hyphen or underscore.")
        @NotBlank @Size(min = 3, max = 100) @Pattern(regexp = "^[A-Za-z0-9._-]+$") String username,

        @Schema(description = "The user can also sign in with it, and receives forgotten-password emails there.")
        @NotBlank @Email @Size(max = 254) String email,

        @NotBlank @Size(max = 100) String firstName,

        @NotBlank @Size(max = 100) String lastName,

        @Schema(description = "Kind of identification document.")
        @NotNull DocumentType idType,

        @Schema(description = "Identification number. It is also the initial password, valid for a limited time; the user must change it at first sign-in.")
        @NotBlank @Size(min = 4, max = 50) @Pattern(regexp = "^[A-Za-z0-9-]+$") String idNumber,

        @NotEmpty Set<Role> roles

) {

    @Override
    public String toString() {
        return "CreateUserRequest[PROTECTED]";
    }
}
