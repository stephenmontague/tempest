package app.tempest.sms.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import app.tempest.sms.entity.Shipment;

/**
 * Repository for Shipment entities. All queries MUST be tenant-scoped to enforce multi-tenant isolation.
 */
@Repository
public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    List<Shipment> findByTenantId(String tenantId);

    List<Shipment> findByTenantIdAndStatus(String tenantId, String status);

    /**
     * Lookup by ID scoped to the tenant, so users can only access their own tenant's shipments.
     */
    Optional<Shipment> findByIdAndTenantId(Long id, String tenantId);

    List<Shipment> findByTenantIdAndOrderId(String tenantId, Long orderId);

    Optional<Shipment> findByTenantIdAndTrackingNumber(String tenantId, String trackingNumber);
}
