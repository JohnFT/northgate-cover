package com.northgate.simple.rating.base.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.simple.rating.base.dto.response.MarketsResponse;
import com.northgate.simple.rating.base.interfaces.ListMarketsTaskInterface;

/** Same path as the main backend: the markets a new quote can use. */
@RestController
public class MarketController {

    private final ListMarketsTaskInterface list;

    public MarketController(ListMarketsTaskInterface list) {
        this.list = list;
    }

    @GetMapping("/api/quotes/markets")
    @PreAuthorize("hasAuthority('QUOTE_CREATE')")
    public MarketsResponse markets() {
        return list.execute();
    }
}
