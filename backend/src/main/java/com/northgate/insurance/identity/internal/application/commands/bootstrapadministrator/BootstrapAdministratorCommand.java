package com.northgate.insurance.identity.internal.application.commands.bootstrapadministrator;

/**
 * Provisions the initial administrator. Issued only by the system at startup;
 * it carries no actor because none exists yet. The email is optional.
 */
public record BootstrapAdministratorCommand(
        String username,
        String email,
        String rawPassword,
        String firstName,
        String lastName,
        String idNumber,
        String reason) {

    public BootstrapAdministratorCommand {
        username = required(username, "Username");
        firstName = required(firstName, "First name");
        lastName = required(lastName, "Last name");
        idNumber = required(idNumber, "Identification number");
        reason = required(reason, "Reason");

        // The password is validated by the password policy, never echoed.
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IllegalArgumentException("Password is required");
        }
    }

    private static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.strip();
    }

    @Override
    public String toString() {
        return "BootstrapAdministratorCommand[PROTECTED]";
    }
}
