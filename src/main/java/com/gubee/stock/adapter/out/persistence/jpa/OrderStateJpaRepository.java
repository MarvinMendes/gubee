package com.gubee.stock.adapter.out.persistence.jpa;

import com.gubee.stock.domain.model.OrderState;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface OrderStateJpaRepository extends JpaRepository<OrderStateEntity, OrderStateId> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM OrderStateEntity o WHERE o.id = :id")
    Optional<OrderStateEntity> findByIdForUpdate(@Param("id") OrderStateId id);

    @Query("""
            SELECT o FROM OrderStateEntity o
            WHERE o.status = :status
              AND (:accountId IS NULL OR o.id.accountId = :accountId)
              AND (:sku IS NULL OR o.sku = :sku)
            ORDER BY o.updatedAt DESC
            """)
    Page<OrderStateEntity> findByStatus(@Param("status") OrderState.Status status,
                                        @Param("accountId") String accountId,
                                        @Param("sku") String sku,
                                        Pageable pageable);
}
