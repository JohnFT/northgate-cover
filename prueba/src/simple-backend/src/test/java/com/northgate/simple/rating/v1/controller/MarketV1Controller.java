package com.northgate.simple.rating.v1.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tests only: a v1 override of one default route. */
@RestController
class MarketV1Controller {

    @GetMapping("/api/v1/quotes/markets")
    Map<String, String> markets() {
        return Map.of("version", "v1");
    }
}
