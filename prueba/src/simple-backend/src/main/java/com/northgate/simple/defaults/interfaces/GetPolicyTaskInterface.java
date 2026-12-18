package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.response.PolicyDetailResponse;
import com.northgate.simple.defaults.beans.response.PolicyResponse;
import java.util.UUID;

/** Contract of GetPolicyTask. */
public interface GetPolicyTaskInterface {

    PolicyDetailResponse execute(UUID policyId);

    PolicyResponse summary(UUID policyId);
}
