package com.northgate.simple.identity.base.interfaces;

import java.util.Optional;

import com.northgate.simple.identity.base.dto.request.IssueTemporaryPasswordRequest;
import com.northgate.simple.identity.base.dto.response.TemporaryPasswordRecipientResponse;

/**
 * Password reset for the BFF (X-Service-Key): stores the temporary password and
 * says who to email it to; empty when nobody can receive it, so callers cannot
 * tell whether the login exists.
 */
public interface IssueTemporaryPasswordTaskInterface {

    Optional<TemporaryPasswordRecipientResponse> execute(String serviceKey, IssueTemporaryPasswordRequest request);
}
