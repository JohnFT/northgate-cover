package com.northgate.simple.identity.base.task;

import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.simple.identity.base.dto.response.CurrentUserResponse;
import com.northgate.simple.identity.base.interfaces.GetCurrentUserTaskInterface;
import com.northgate.simple.identity.base.marshaller.UserMarshaller;
import com.northgate.simple.identity.common.service.UserAccount;

@Component
public class GetCurrentUserTask implements GetCurrentUserTaskInterface {

    private final UserAccount accounts;

    public GetCurrentUserTask(UserAccount accounts) {
        this.accounts = accounts;
    }

    @Override
    @Transactional(readOnly = true)
    public CurrentUserResponse execute(UUID userId) {
        var account = accounts.load(userId);
        return UserMarshaller.toCurrentUser(account.user(), account.credentials());
    }
}
