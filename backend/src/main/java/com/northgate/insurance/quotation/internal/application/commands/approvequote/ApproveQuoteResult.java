package com.northgate.insurance.quotation.internal.application.commands.approvequote;

import java.util.UUID;

public record ApproveQuoteResult(UUID quoteId, long aggregateVersion) {

}
