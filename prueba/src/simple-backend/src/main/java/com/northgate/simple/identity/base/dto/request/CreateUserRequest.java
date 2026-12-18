package com.northgate.simple.identity.base.dto.request;

import com.northgate.simple.shared.constants.Enums.Role;

import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @NotBlank @Size(max = 100) String username,
        @Email @Size(max = 255) String email,
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @Size(max = 20) String idType,
        @NotBlank @Size(max = 50) String idNumber,
        @NotEmpty List<Role> roles) {
}
