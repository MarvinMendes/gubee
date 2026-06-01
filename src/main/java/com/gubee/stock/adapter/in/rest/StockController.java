package com.gubee.stock.adapter.in.rest;

import com.gubee.stock.adapter.in.rest.dto.MarketplaceProjectionResponse;
import com.gubee.stock.adapter.in.rest.dto.StockBalanceResponse;
import com.gubee.stock.adapter.in.rest.dto.StockMovementResponse;
import com.gubee.stock.domain.model.StockBalance;
import com.gubee.stock.domain.port.in.GetAuditTrailUseCase;
import com.gubee.stock.domain.port.in.GetMarketplaceProjectionUseCase;
import com.gubee.stock.domain.port.in.QueryStockUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/stock")
@Tag(name = "Stock", description = "Current balance, marketplace projections and audit trail queries")
public class StockController {

    private final QueryStockUseCase queryStockUseCase;
    private final GetAuditTrailUseCase auditTrailUseCase;
    private final GetMarketplaceProjectionUseCase projectionUseCase;

    public StockController(QueryStockUseCase queryStockUseCase,
                           GetAuditTrailUseCase auditTrailUseCase,
                           GetMarketplaceProjectionUseCase projectionUseCase) {
        this.queryStockUseCase = queryStockUseCase;
        this.auditTrailUseCase = auditTrailUseCase;
        this.projectionUseCase = projectionUseCase;
    }

    @Operation(summary = "Current available stock for an account/SKU (master, source of truth)")
    @GetMapping("/{accountId}/{sku}")
    public ResponseEntity<StockBalanceResponse> getBalance(@PathVariable String accountId, @PathVariable String sku) {
        return queryStockUseCase.findBalance(accountId, sku)
                .map(StockBalanceResponse::from)
                .map(ResponseEntity::ok)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Balance not found"));
    }

    @Operation(summary = "Paginated audit trail of stock movements")
    @GetMapping("/{accountId}/{sku}/movements")
    public ResponseEntity<List<StockMovementResponse>> getMovements(
            @PathVariable String accountId,
            @PathVariable String sku,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        List<StockMovementResponse> body = auditTrailUseCase
                .findMovements(accountId, sku, page, size)
                .stream()
                .map(StockMovementResponse::from)
                .toList();
        return ResponseEntity.ok(body);
    }

    @Operation(summary = "Per-marketplace projection of the synced stock plus divergence vs. master")
    @GetMapping("/{accountId}/{sku}/marketplaces")
    public ResponseEntity<List<MarketplaceProjectionResponse>> getMarketplaceProjections(
            @PathVariable String accountId,
            @PathVariable String sku) {
        int master = queryStockUseCase.findBalance(accountId, sku)
                .map(StockBalance::availableQuantity)
                .orElse(0);
        List<MarketplaceProjectionResponse> body = projectionUseCase.findProjections(accountId, sku).stream()
                .map(p -> MarketplaceProjectionResponse.from(p, master))
                .toList();
        return ResponseEntity.ok(body);
    }
}
