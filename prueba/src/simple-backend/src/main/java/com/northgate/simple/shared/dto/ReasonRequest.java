package com.northgate.simple.shared.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of commands that only need a reason: approve, reject, issue, withdraw. */
public record ReasonRequest(@NotBlank @Size(max = 500) String reason) {
}
