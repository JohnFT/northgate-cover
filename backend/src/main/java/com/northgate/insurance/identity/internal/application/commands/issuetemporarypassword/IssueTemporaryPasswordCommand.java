package com.northgate.insurance.identity.internal.application.commands.issuetemporarypassword;

import java.util.Objects;

/**
 * Issues a temporary password for a user who forgot theirs. Sent by the BFF,
 * which generated the password and delivers it by email.
 *
 * @param login             username or email address, as the user typed it
 * @param temporaryPassword the generated password; never logged
 */
public record IssueTemporaryPasswordCommand(
        String login,
        String temporaryPassword) {

    public IssueTemporaryPasswordCommand {
        if (login == null || login.isBlank()) {
            throw new IllegalArgumentException("Login is required");
        }

        Objects.requireNonNull(temporaryPassword, "Temporary password is required");

        login = login.strip();
    }

    @Override
    public String toString() {
        return "IssueTemporaryPasswordCommand[PROTECTED]";
    }
}
