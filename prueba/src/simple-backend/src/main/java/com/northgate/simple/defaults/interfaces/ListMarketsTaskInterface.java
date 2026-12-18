package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.models.Market;
import java.util.List;

/** Contract of ListMarketsTask. */
public interface ListMarketsTaskInterface {

    List<Market> execute();
}
