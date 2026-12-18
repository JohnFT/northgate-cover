package com.northgate.simple.shared.web;

import com.northgate.simple.shared.exception.ApiException;

/** page ≥ 0, 1 ≤ size ≤ 100. */
public final class Paging {

    private Paging() {
    }

    public static void check(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.invalid("INVALID_PAGE", "page must be ≥ 0 and size between 1 and 100");
        }
    }
}
