package com.northgate.simple.defaults.controllers;

import com.northgate.simple.defaults.exceptions.ApiException;

/** page ≥ 0, 1 ≤ size ≤ 100. */
final class Paging {

    private Paging() {
    }

    static void check(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.invalid("INVALID_PAGE", "page must be ≥ 0 and size between 1 and 100");
        }
    }
}
