package com.northgate.simple.rating.base.interfaces;

import java.util.UUID;

public interface CancelMarketPeriodTaskInterface {
    void execute(UUID periodId);
}
