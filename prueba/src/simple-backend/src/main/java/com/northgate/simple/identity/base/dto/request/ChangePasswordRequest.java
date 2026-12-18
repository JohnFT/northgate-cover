package com.northgate.simple.identity.base.dto.request;

import jakarta.validation.constraints.NotBlank;

/** The length policy is checked by the task (PASSWORD_POLICY_VIOLATION), like the main backend. */
public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank String newPassword) {
}
