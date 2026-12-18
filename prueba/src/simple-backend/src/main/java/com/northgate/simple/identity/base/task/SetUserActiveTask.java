package com.northgate.simple.identity.base.task;

import com.northgate.simple.identity.base.dto.response.UserResponse;
import com.northgate.simple.identity.base.interfaces.SetUserActiveTaskInterface;
import com.northgate.simple.identity.base.marshaller.UserMarshaller;
import com.northgate.simple.identity.common.service.UserAccount;
import com.northgate.simple.shared.exception.ApiException;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Enables or disables a user. Administrators cannot disable themselves. */
@Component
public class SetUserActiveTask implements SetUserActiveTaskInterface {

    private final UserAccount accounts;

    public SetUserActiveTask(UserAccount accounts) {
        this.accounts = accounts;
    }

    @Override
    @Transactional
    public UserResponse execute(UUID id, boolean active, UUID actor) {
        if (!active && id.equals(actor)) {
            throw ApiException.conflict("CANNOT_DISABLE_SELF", "You cannot disable your own user");
        }
        var account = accounts.load(id);
        account.user().setActive(active);
        return UserMarshaller.toResponse(account.user(), account.credentials());
    }
}
