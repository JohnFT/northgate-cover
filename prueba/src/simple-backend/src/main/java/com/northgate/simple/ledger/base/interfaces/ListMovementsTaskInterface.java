package com.northgate.simple.ledger.base.interfaces;

import com.northgate.simple.ledger.base.dto.response.MovementResponse;
import com.northgate.simple.shared.model.PageResult;

import java.util.UUID;

/** Contract of ListMovementsTask. */
public interface ListMovementsTaskInterface {

    PageResult<MovementResponse> execute(UUID policyId, int page, int size);
}
