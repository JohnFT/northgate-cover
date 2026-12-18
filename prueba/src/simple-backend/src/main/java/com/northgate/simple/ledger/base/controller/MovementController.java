package com.northgate.simple.ledger.base.controller;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.northgate.simple.ledger.base.dto.response.MovementResponse;
import com.northgate.simple.ledger.base.interfaces.ListMovementsTaskInterface;
import com.northgate.simple.shared.model.PageResult;
import com.northgate.simple.shared.web.Paging;

/** Premium ledger of a policy. */
@RestController
public class MovementController {

    private final ListMovementsTaskInterface movements;

    public MovementController(ListMovementsTaskInterface movements) {
        this.movements = movements;
    }

    @GetMapping("/api/policies/{id}/movements")
    @PreAuthorize("hasAuthority('POLICY_READ')")
    public PageResult<MovementResponse> movements(@PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        Paging.check(page, size);
        return movements.execute(id, page, size);
    }
}
