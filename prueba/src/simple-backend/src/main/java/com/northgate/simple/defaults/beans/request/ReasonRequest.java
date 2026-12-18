package com.northgate.simple.defaults.beans.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of commands that only need a reason: approve, reject, issue, withdraw. */
public record ReasonRequest(@NotBlank @Size(max = 500) String reason) {
}
