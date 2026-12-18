package com.northgate.simple.identity.base.interfaces;

import java.util.UUID;

import com.northgate.simple.identity.base.dto.response.CurrentUserResponse;

public interface GetCurrentUserTaskInterface {

    CurrentUserResponse execute(UUID userId);
}
