package app.tempest.sms.temporal.nexus;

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
import app.tempest.common.nexus.SmsNexusService;
import app.tempest.sms.temporal.activities.FetchFedExRatesActivity;
import app.tempest.sms.temporal.activities.FetchUPSRatesActivity;
import app.tempest.sms.temporal.activities.FetchUSPSRatesActivity;
import app.tempest.sms.temporal.activities.SmsActivities;
import app.tempest.temporal.nexus.ActivityStartOptions;
import io.nexusrpc.handler.ServiceImpl;
import io.temporal.client.StartActivityOptions;
import io.temporal.nexus.TemporalNexusClient;
import io.temporal.nexus.TemporalOperation;
import io.temporal.nexus.TemporalOperationResult;
import io.temporal.nexus.TemporalOperationStartContext;

/**
 * Handles the SMS Nexus service. Each operation is backed by a Standalone Activity on sms-tasks and completes when the activity
 * returns. Carrier rate fetches use the longer carrier retry policy.
 */
@ServiceImpl(service = SmsNexusService.class)
public class SmsNexusServiceImpl {

    @TemporalOperation
    public TemporalOperationResult<CreateShipmentResult> createShipment(
            TemporalOperationStartContext context,
            TemporalNexusClient client,
            CreateShipmentRequest request) {
        StartActivityOptions options = ActivityStartOptions.forRequest("sms-create-shipment", context);

        return client.startActivity(SmsActivities.class, SmsActivities::createShipment, request, options);
    }

    @TemporalOperation
    public TemporalOperationResult<GenerateShippingLabelResult> generateLabel(
            TemporalOperationStartContext context,
            TemporalNexusClient client,
            GenerateShippingLabelRequest request) {
        StartActivityOptions options = ActivityStartOptions.forRequest("sms-generate-label", context);

        return client.startActivity(SmsActivities.class, SmsActivities::generateLabel, request, options);
    }

    @TemporalOperation
    public TemporalOperationResult<ConfirmShipmentResult> confirmShipment(
            TemporalOperationStartContext context,
            TemporalNexusClient client,
            ConfirmShipmentRequest request) {
        StartActivityOptions options = ActivityStartOptions.forRequest("sms-confirm-shipment", context);

        return client.startActivity(SmsActivities.class, SmsActivities::confirmShipment, request, options);
    }

    @TemporalOperation
    public TemporalOperationResult<SelectRateResult> selectRate(
            TemporalOperationStartContext context,
            TemporalNexusClient client,
            SelectRateRequest request) {
        StartActivityOptions options = ActivityStartOptions.forRequest("sms-select-rate", context);

        return client.startActivity(SmsActivities.class, SmsActivities::selectRate, request, options);
    }

    @TemporalOperation
    public TemporalOperationResult<FetchRatesResult> fetchUSPSRates(
            TemporalOperationStartContext context,
            TemporalNexusClient client,
            FetchRatesRequest request) {
        StartActivityOptions options = ActivityStartOptions.forCarrierRequest("sms-rates-usps", context);

        return client.startActivity(FetchUSPSRatesActivity.class, FetchUSPSRatesActivity::fetchUSPSRates, request, options);
    }

    @TemporalOperation
    public TemporalOperationResult<FetchRatesResult> fetchUPSRates(
            TemporalOperationStartContext context,
            TemporalNexusClient client,
            FetchRatesRequest request) {
        StartActivityOptions options = ActivityStartOptions.forCarrierRequest("sms-rates-ups", context);

        return client.startActivity(FetchUPSRatesActivity.class, FetchUPSRatesActivity::fetchUPSRates, request, options);
    }

    @TemporalOperation
    public TemporalOperationResult<FetchRatesResult> fetchFedExRates(
            TemporalOperationStartContext context,
            TemporalNexusClient client,
            FetchRatesRequest request) {
        StartActivityOptions options = ActivityStartOptions.forCarrierRequest("sms-rates-fedex", context);

        return client.startActivity(FetchFedExRatesActivity.class, FetchFedExRatesActivity::fetchFedExRates, request, options);
    }
}
