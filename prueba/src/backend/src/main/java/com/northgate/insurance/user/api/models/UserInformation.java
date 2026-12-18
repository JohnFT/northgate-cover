package com.northgate.insurance.user.api.models;

/**
 * @param email the normalized email address, or {@code null} if the user has
 *              none
 */
public record UserInformation(
        UserId id,
        String username,
        String email,
        String firstName,
        String lastName,
        boolean active) {

    public String fullName() {
        return firstName + " " + lastName;
    }
}