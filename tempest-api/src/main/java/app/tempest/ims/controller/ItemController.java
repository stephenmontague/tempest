package app.tempest.ims.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.tempest.common.security.SecurityUtils;
import app.tempest.ims.entity.Item;
import app.tempest.ims.repository.ItemRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Controller for Item operations. All operations are tenant-scoped - tenantId is extracted from JWT, never from request body.
 */
@Slf4j
@RestController
@RequestMapping("/items")
@RequiredArgsConstructor
public class ItemController {

    private final ItemRepository itemRepository;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'WAREHOUSE_ASSOCIATE', 'INTEGRATION')")
    public ResponseEntity<List<Item>> getItems(@AuthenticationPrincipal Jwt jwt) {
        String tenantId = SecurityUtils.requireTenantId(jwt);

        log.debug("Fetching items for tenant: {}", tenantId);

        List<Item> items = itemRepository.findByTenantId(tenantId);

        return ResponseEntity.ok(items);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'WAREHOUSE_ASSOCIATE', 'INTEGRATION')")
    public ResponseEntity<Item> getItem(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        String tenantId = SecurityUtils.requireTenantId(jwt);

        log.debug("Fetching item {} for tenant: {}", id, tenantId);

        return itemRepository.findByIdAndTenantId(id, tenantId).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/sku/{sku}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'WAREHOUSE_ASSOCIATE', 'INTEGRATION')")
    public ResponseEntity<Item> getItemBySku(@PathVariable String sku, @AuthenticationPrincipal Jwt jwt) {
        String tenantId = SecurityUtils.requireTenantId(jwt);

        log.debug("Fetching item with SKU {} for tenant: {}", sku, tenantId);

        return itemRepository.findByTenantIdAndSku(tenantId, sku).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    /**
     * Search active items by SKU prefix, for autocomplete/typeahead. An empty query returns every active item.
     */
    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'WAREHOUSE_ASSOCIATE', 'INTEGRATION')")
    public ResponseEntity<List<Item>> searchItems(
            @RequestParam(name = "q", defaultValue = "") String query,
            @AuthenticationPrincipal Jwt jwt) {
        String tenantId = SecurityUtils.requireTenantId(jwt);

        log.debug("Searching items with query '{}' for tenant: {}", query, tenantId);

        List<Item> items;

        if (query.isEmpty()) {
            items = itemRepository.findByTenantIdAndActiveTrue(tenantId);
        } else {
            items = itemRepository.findByTenantIdAndActiveTrueAndSkuStartingWithIgnoreCase(tenantId, query);
        }

        return ResponseEntity.ok(items);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    public ResponseEntity<Item> createItem(@RequestBody CreateItemRequest request, @AuthenticationPrincipal Jwt jwt) {
        String tenantId = SecurityUtils.requireTenantId(jwt);
        String userId = SecurityUtils.getUserId(jwt).orElse(null);

        log.info("Creating item with SKU {} for tenant: {} by user: {}", request.sku(), tenantId, userId);

        Item item = Item.builder().sku(request.sku()).name(request.name()).description(request.description()).active(true).build();

        // Set tenant and audit fields from JWT - never from request body
        item.setTenantId(tenantId);
        item.setCreatedByUserId(userId);
        item.setUpdatedByUserId(userId);

        Item saved = itemRepository.save(item);

        log.info("Created item {} for tenant: {}", saved.getId(), tenantId);

        return ResponseEntity.ok(saved);
    }

    /**
     * Request DTO for creating an item. tenantId is deliberately not included - it comes from the JWT.
     */
    public record CreateItemRequest(String sku, String name, String description) {
    }
}
