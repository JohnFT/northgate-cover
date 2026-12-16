package com.northgate.insurance.user.api.models;

public record UserInformation(
        UserId id,
        String username,
        String firstName,
        String lastName,
        boolean active) {

    public String fullName() {
        return firstName + " " + lastName;
    }
}