package com.northgate.simple.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.simple.bean.model.Market;
import com.northgate.simple.task.quote.ListMarketsTask;

@RestController
@RequestMapping("/api/markets")
public class MarketController {

    private final ListMarketsTask list;

    public MarketController(ListMarketsTask list) {
        this.list = list;
    }

    @GetMapping
    public List<Market> list() {
        return list.execute();
    }
}
