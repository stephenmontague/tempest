package app.tempest.common.nexus;

import app.tempest.common.dto.requests.AllocateInventoryRequest;
import app.tempest.common.dto.requests.ConsumeInventoryRequest;
import app.tempest.common.dto.requests.ReleaseInventoryRequest;
import app.tempest.common.dto.results.AllocateInventoryResult;
import app.tempest.common.dto.results.ConsumeInventoryResult;
import app.tempest.common.dto.results.ReleaseInventoryResult;
import io.nexusrpc.Operation;
import io.nexusrpc.Service;

/**
 * The Inventory Management (IMS) service contract. Callers reach it through the {@link NexusEndpoints#IMS} endpoint, which routes
 * to the ims-tasks queue in the tempest-ims namespace. Callers never see IMS's task queue, namespace or activity code.
 */
@Service
public interface ImsNexusService {

    /** Reserves stock for one order line. */
    @Operation
    AllocateInventoryResult allocate(AllocateInventoryRequest request);

    /** Gives back stock reserved by {@link #allocate}; used when a wave is cancelled. */
    @Operation
    ReleaseInventoryResult releaseInventory(ReleaseInventoryRequest request);

    /** Takes reserved stock off the shelf once it has been picked. */
    @Operation
    ConsumeInventoryResult consumeInventory(ConsumeInventoryRequest request);
}
