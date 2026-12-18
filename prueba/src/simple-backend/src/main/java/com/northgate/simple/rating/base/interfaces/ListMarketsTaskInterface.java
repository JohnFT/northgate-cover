package com.northgate.simple.rating.base.interfaces;

import com.northgate.simple.rating.common.model.Market;

import java.util.List;

/** Contract of ListMarketsTask. */
public interface ListMarketsTaskInterface {

    List<Market> execute();
}
