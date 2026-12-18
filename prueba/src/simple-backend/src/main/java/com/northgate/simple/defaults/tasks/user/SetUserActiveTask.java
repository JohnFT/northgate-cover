package com.northgate.simple.defaults.tasks.user;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.defaults.beans.response.UserResponse;
import com.northgate.simple.defaults.exceptions.ApiException;
import com.northgate.simple.defaults.interfaces.SetUserActiveTaskInterface;
import com.northgate.simple.defaults.marshallers.UserMarshaller;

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
