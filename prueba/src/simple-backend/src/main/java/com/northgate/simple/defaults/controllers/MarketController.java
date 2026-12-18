package com.northgate.simple.defaults.controllers;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.simple.defaults.models.Market;
import com.northgate.simple.defaults.interfaces.ListMarketsTaskInterface;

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
