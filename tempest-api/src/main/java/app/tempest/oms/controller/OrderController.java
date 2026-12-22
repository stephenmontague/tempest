package app.tempest.oms.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import app.tempest.common.dto.results.CreateOrderResult;
import app.tempest.common.security.SecurityUtils;
import app.tempest.oms.dto.CancelOrderRequest;
import app.tempest.oms.dto.CreateOrderCommand;
import app.tempest.oms.dto.CreateOrderLineRequest;
import app.tempest.oms.dto.CreateOrderRequest;
import app.tempest.oms.dto.CreateOrderResponse;
import app.tempest.oms.dto.OrderLineCommand;
import app.tempest.oms.entity.Order;
import app.tempest.oms.entity.OrderLine;
import app.tempest.oms.service.OrderService;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @GetMapping
    public ResponseEntity<List<Order>> getOrders(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String sku,
            @AuthenticationPrincipal Jwt jwt) {
        String tenantId = SecurityUtils.requireTenantId(jwt);

        List<Order> orders = orderService.getOrders(tenantId, status, sku);

        return ResponseEntity.ok(orders);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Order> getOrder(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        String tenantId = SecurityUtils.requireTenantId(jwt);

        return orderService.getOrder(id, tenantId).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/lines")
    public ResponseEntity<List<OrderLine>> getOrderLines(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        String tenantId = SecurityUtils.requireTenantId(jwt);

        return orderService.getOrderLines(id, tenantId).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<CreateOrderResponse> createOrder(@RequestBody CreateOrderRequest request, @AuthenticationPrincipal Jwt jwt) {
        String tenantId = SecurityUtils.requireTenantId(jwt);
        String userId = SecurityUtils.getUserId(jwt).orElse(null);

        CreateOrderCommand command = toCommand(request, tenantId, userId);

        CreateOrderResult result = orderService.createOrder(command);

        CreateOrderResponse response = new CreateOrderResponse(result.getOrderId(), result.getStatus(), request.externalOrderId());

        return ResponseEntity.ok(response);
    }

    @GetMapping("/counts")
    public ResponseEntity<Map<String, Long>> getOrderCounts(@AuthenticationPrincipal Jwt jwt) {
        String tenantId = SecurityUtils.requireTenantId(jwt);

        Map<String, Long> countsByStatus = orderService.getOrderCounts(tenantId);

        return ResponseEntity.ok(countsByStatus);
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<Void> cancelOrder(
            @PathVariable Long id,
            @RequestBody CancelOrderRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        String tenantId = SecurityUtils.requireTenantId(jwt);

        boolean cancelled = orderService.cancelOrder(id, tenantId, request.reason());

        if (cancelled) {
            return ResponseEntity.ok().build();
        }

        return ResponseEntity.notFound().build();
    }

    @GetMapping("/{id}/workflow-status")
    public ResponseEntity<OrderService.WorkflowStatus> getWorkflowStatus(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        String tenantId = SecurityUtils.requireTenantId(jwt);

        return orderService.getOrderWorkflowStatus(id, tenantId).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    /**
     * Builds the service command from the request body. Tenant and user come from the JWT, never from the request.
     */
    private CreateOrderCommand toCommand(CreateOrderRequest request, String tenantId, String userId) {
        List<OrderLineCommand> lines = toLineCommands(request.lines());

        return new CreateOrderCommand(
                tenantId,
                userId,
                request.externalOrderId(),
                request.customerEmail(),
                request.customerName(),
                request.shippingAddressLine1(),
                request.shippingAddressLine2(),
                request.shippingCity(),
                request.shippingState(),
                request.shippingPostalCode(),
                request.shippingCountry(),
                lines);
    }

    /**
     * An order may be submitted without lines; that becomes an empty list rather than null.
     */
    private List<OrderLineCommand> toLineCommands(List<CreateOrderLineRequest> lineRequests) {
        if (lineRequests == null) {
            return List.of();
        }

        return lineRequests.stream().map(this::toLineCommand).toList();
    }

    private OrderLineCommand toLineCommand(CreateOrderLineRequest request) {
        return new OrderLineCommand(request.sku(), request.quantity(), request.unitPrice());
    }
}
