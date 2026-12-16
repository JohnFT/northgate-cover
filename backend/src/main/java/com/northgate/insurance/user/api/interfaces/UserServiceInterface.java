package com.northgate.insurance.user.api.interfaces;

import java.util.Optional;

import com.northgate.insurance.user.api.models.UserId;
import com.northgate.insurance.user.api.models.UserInformation;

public interface UserServiceInterface {

    Optional<UserInformation> findById(UserId userId);

    Optional<UserInformation> findByUsername(String username);
}