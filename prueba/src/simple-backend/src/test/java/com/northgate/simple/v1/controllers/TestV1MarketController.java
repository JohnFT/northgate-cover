package com.northgate.simple.v1.controllers;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Tests only: a v1 override of one default route. */
@RestController
class TestV1MarketController {

    @GetMapping("/api/v1/markets")
    Map<String, String> markets() {
        return Map.of("version", "v1");
    }
}
