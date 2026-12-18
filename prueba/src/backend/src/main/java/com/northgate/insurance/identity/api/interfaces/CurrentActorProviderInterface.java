package com.northgate.insurance.identity.api.interfaces;

import com.northgate.insurance.user.api.models.UserId;

public interface CurrentActorProviderInterface {

    UserId requireCurrentActor();
}