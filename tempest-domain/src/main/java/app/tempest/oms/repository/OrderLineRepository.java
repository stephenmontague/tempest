package app.tempest.oms.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import app.tempest.oms.entity.OrderLine;

/**
 * Repository for OrderLine entities. All queries MUST be tenant-scoped to enforce multi-tenant isolation.
 */
@Repository
public interface OrderLineRepository extends JpaRepository<OrderLine, Long> {

    List<OrderLine> findByOrderId(Long orderId);

    List<OrderLine> findByOrderIdAndTenantId(Long orderId, String tenantId);
}
