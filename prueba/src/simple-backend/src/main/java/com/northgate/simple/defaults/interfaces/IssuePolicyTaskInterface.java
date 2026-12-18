package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.response.CommandResponse;
import java.util.UUID;

/** Turns an open, issuable quote into an annual policy with version 1 and its ISSUE movement. */
public interface IssuePolicyTaskInterface {

    CommandResponse execute(UUID quoteId, String reason, UUID actor);
}
