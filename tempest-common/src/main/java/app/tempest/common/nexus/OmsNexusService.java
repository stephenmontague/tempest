package app.tempest.common.nexus;

import app.tempest.common.dto.requests.MarkOrderReservedRequest;
import app.tempest.common.dto.requests.MarkOrderShippedRequest;
import app.tempest.common.dto.results.MarkOrderReservedResult;
import app.tempest.common.dto.results.MarkOrderShippedResult;
import io.nexusrpc.Operation;
import io.nexusrpc.Service;

/**
 * The Order Management (OMS) service contract. Callers reach it through the {@link NexusEndpoints#OMS} endpoint, which routes to
 * the oms-tasks queue in the tempest-oms namespace.
 */
@Service
public interface OmsNexusService {

    /** Moves an order to RESERVED once its inventory is allocated. */
    @Operation
    MarkOrderReservedResult markOrderReserved(MarkOrderReservedRequest request);

    /** Moves an order to SHIPPED once its shipment is confirmed. */
    @Operation
    MarkOrderShippedResult markOrderShipped(MarkOrderShippedRequest request);
}
