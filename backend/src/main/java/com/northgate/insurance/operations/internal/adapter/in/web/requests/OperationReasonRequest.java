package com.northgate.insurance.operations.internal.adapter.in.web.requests;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "OperationReasonRequest", description = "Mandatory operator justification, recorded in the immutable "
        + "audit log together with the actor and the time.")
public record OperationReasonRequest(
        @Schema(example = "Queue binding corrected in change CHG-1234; republishing", maxLength = 500)
        @NotBlank @Size(max = 500) String reason) {
}
