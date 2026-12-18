package com.northgate.simple.identity.base.dto.request;

import java.util.List;

import com.northgate.simple.shared.constants.Enums.IdType;
import com.northgate.simple.shared.constants.Enums.Role;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The identification number is the user's initial password. */
public record CreateUserRequest(
        @NotBlank @Size(max = 100) String username,
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotNull IdType idType,
        @NotBlank @Size(max = 50) String idNumber,
        @NotEmpty List<@NotNull Role> roles) {
}
