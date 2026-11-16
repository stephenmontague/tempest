package app.tempest.common.nexus;

import app.tempest.common.dto.requests.ConfirmShipmentRequest;
import app.tempest.common.dto.requests.CreateShipmentRequest;
import app.tempest.common.dto.requests.FetchRatesRequest;
import app.tempest.common.dto.requests.GenerateShippingLabelRequest;
import app.tempest.common.dto.requests.SelectRateRequest;
import app.tempest.common.dto.results.ConfirmShipmentResult;
import app.tempest.common.dto.results.CreateShipmentResult;
import app.tempest.common.dto.results.FetchRatesResult;
import app.tempest.common.dto.results.GenerateShippingLabelResult;
import app.tempest.common.dto.results.SelectRateResult;
import io.nexusrpc.Operation;
import io.nexusrpc.Service;

/**
 * The Shipping Management (SMS) service contract. Callers reach it through the {@link NexusEndpoints#SMS} endpoint, which routes
 * to the sms-tasks queue in the tempest-sms namespace.
 */
@Service
public interface SmsNexusService {

    /** Creates the shipment record for an order. Returns the existing one if it was already created. */
    @Operation
    CreateShipmentResult createShipment(CreateShipmentRequest request);

    /** Buys (today: simulates) a carrier label and tracking number. */
    @Operation
    GenerateShippingLabelResult generateLabel(GenerateShippingLabelRequest request);

    /** Marks a shipment as handed to the carrier. */
    @Operation
    ConfirmShipmentResult confirmShipment(ConfirmShipmentRequest request);

    /** Saves the carrier and service level a user picked during rate shopping. */
    @Operation
    SelectRateResult selectRate(SelectRateRequest request);

    @Operation
    FetchRatesResult fetchUSPSRates(FetchRatesRequest request);

    @Operation
    FetchRatesResult fetchUPSRates(FetchRatesRequest request);

    @Operation
    FetchRatesResult fetchFedExRates(FetchRatesRequest request);
}
