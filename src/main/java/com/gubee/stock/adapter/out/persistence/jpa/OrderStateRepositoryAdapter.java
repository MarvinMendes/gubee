package com.gubee.stock.adapter.out.persistence.jpa;

import com.gubee.stock.domain.model.OrderState;
import com.gubee.stock.domain.port.out.OrderStateRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
public class OrderStateRepositoryAdapter implements OrderStateRepository {

    private final OrderStateJpaRepository jpa;

    public OrderStateRepositoryAdapter(OrderStateJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<OrderState> findForUpdate(String marketplace, String accountId, String externalOrderId) {
        return jpa.findByIdForUpdate(new OrderStateId(marketplace, accountId, externalOrderId))
                .map(OrderStateEntity::toDomain);
    }

    @Override
    public Optional<OrderState> findByKey(String marketplace, String accountId, String externalOrderId) {
        return jpa.findById(new OrderStateId(marketplace, accountId, externalOrderId))
                .map(OrderStateEntity::toDomain);
    }

    @Override
    public OrderState save(OrderState orderState) {
        OrderStateId id = new OrderStateId(orderState.marketplace(), orderState.accountId(), orderState.externalOrderId());
        OrderStateEntity entity = jpa.findById(id).orElseGet(() -> OrderStateEntity.fromDomain(orderState));
        entity.applyFromDomain(orderState);
        return jpa.save(entity).toDomain();
    }

    @Override
    public List<OrderState> findPending(String accountId, String sku, int page, int size) {
        return jpa.findByStatus(OrderState.Status.PENDING_CANCEL,
                        blankToNull(accountId), blankToNull(sku), PageRequest.of(page, size))
                .map(OrderStateEntity::toDomain)
                .getContent();
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value;
    }
}
