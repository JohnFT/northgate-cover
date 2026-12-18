package com.northgate.simple.policy.base.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.simple.policy.base.dto.response.IssuePolicyResponse;
import com.northgate.simple.policy.base.interfaces.IssuePolicyTaskInterface;
import com.northgate.simple.shared.dto.ReasonRequest;
import com.northgate.simple.shared.web.Actor;

import jakarta.validation.Valid;

/** Issuing turns a quote into a policy, so it belongs to the policy module (path kept under /quotes). */
@RestController
public class PolicyIssueController {

    private final IssuePolicyTaskInterface issue;

    public PolicyIssueController(IssuePolicyTaskInterface issue) {
        this.issue = issue;
    }

    @PostMapping("/api/quotes/{id}/issue")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('POLICY_ISSUE')")
    public IssuePolicyResponse issue(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return issue.execute(id, request.reason(), Actor.of(jwt));
    }
}
