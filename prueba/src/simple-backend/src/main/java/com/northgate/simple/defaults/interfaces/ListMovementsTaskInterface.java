package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.response.MovementResponse;
import com.northgate.simple.defaults.models.PageResult;
import java.util.UUID;

/** Contract of ListMovementsTask. */
public interface ListMovementsTaskInterface {

    PageResult<MovementResponse> execute(UUID policyId, int page, int size);
}
