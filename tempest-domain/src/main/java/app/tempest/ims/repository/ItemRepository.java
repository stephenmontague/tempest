package app.tempest.ims.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import app.tempest.ims.entity.Item;

/**
 * Repository for Item entities. All queries MUST be tenant-scoped to enforce multi-tenant isolation.
 */
@Repository
public interface ItemRepository extends JpaRepository<Item, Long> {

    List<Item> findByTenantId(String tenantId);

    List<Item> findByTenantIdAndActiveTrue(String tenantId);

    /**
     * Lookup by ID scoped to the tenant, so users can only access their own tenant's items.
     */
    Optional<Item> findByIdAndTenantId(Long id, String tenantId);

    /**
     * SKU is unique per tenant, not globally.
     */
    Optional<Item> findByTenantIdAndSku(String tenantId, String sku);

    boolean existsByTenantIdAndSku(String tenantId, String sku);

    /**
     * Case-insensitive SKU prefix search over active items, used for autocomplete/typeahead.
     */
    List<Item> findByTenantIdAndActiveTrueAndSkuStartingWithIgnoreCase(String tenantId, String skuPrefix);
}
