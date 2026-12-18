package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.request.EndorseRequest;
import com.northgate.simple.defaults.beans.response.CommandResponse;
import java.util.UUID;

/** Adds a policy version with the new insured value and records the prorated ENDORSEMENT movement. */
public interface EndorsePolicyTaskInterface {

    CommandResponse execute(UUID policyId, EndorseRequest request, UUID actor);
}
