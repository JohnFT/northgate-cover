package com.northgate.simple.rating.base.controller;

import com.northgate.simple.rating.base.interfaces.ListMarketsTaskInterface;
import com.northgate.simple.rating.common.model.Market;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/markets")
public class MarketController {

    private final ListMarketsTaskInterface list;

    public MarketController(ListMarketsTaskInterface list) {
        this.list = list;
    }

    @GetMapping
    public List<Market> list() {
        return list.execute();
    }
}
