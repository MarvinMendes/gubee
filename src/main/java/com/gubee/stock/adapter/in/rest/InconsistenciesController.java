package com.gubee.stock.adapter.in.rest;

import com.gubee.stock.adapter.in.rest.dto.InconsistencyResponse;
import com.gubee.stock.domain.port.in.GetInconsistenciesUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/inconsistencies")
@Tag(name = "Inconsistencies",
        description = "Operational anomalies surfaced by the reconciliation pipeline " +
                "(flagged movements + pending orders)")
public class InconsistenciesController {

    private final GetInconsistenciesUseCase useCase;

    public InconsistenciesController(GetInconsistenciesUseCase useCase) {
        this.useCase = useCase;
    }

    @Operation(summary = "Lists flagged movements (NEGATIVE_BALANCE, OUT_OF_ORDER, LOGICAL_DUPLICATE, DEFERRED) " +
            "and pending orders (PENDING_CANCEL).")
    @GetMapping
    public ResponseEntity<InconsistencyResponse> list(
            @Parameter(description = "Optional account filter") @RequestParam(required = false) String accountId,
            @Parameter(description = "Optional SKU filter") @RequestParam(required = false) String sku,
            @Parameter(description = "FLAGGED_MOVEMENT or PENDING_ORDER; omit to return both")
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(InconsistencyResponse.from(
                useCase.findInconsistencies(accountId, sku, type, page, size)));
    }
}
