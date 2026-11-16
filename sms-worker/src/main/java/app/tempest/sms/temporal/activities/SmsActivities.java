package app.tempest.sms.temporal.activities;

import app.tempest.common.dto.requests.ConfirmShipmentRequest;
import app.tempest.common.dto.requests.CreateShipmentRequest;
import app.tempest.common.dto.requests.GenerateShippingLabelRequest;
import app.tempest.common.dto.requests.SelectRateRequest;
import app.tempest.common.dto.results.ConfirmShipmentResult;
import app.tempest.common.dto.results.CreateShipmentResult;
import app.tempest.common.dto.results.GenerateShippingLabelResult;
import app.tempest.common.dto.results.SelectRateResult;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

/**
 * Shipment activities. Internal to SMS: other services reach them only through the SMS Nexus service, whose handler starts
 * each one as a Standalone Activity on the sms-tasks queue.
 */
@ActivityInterface
public interface SmsActivities {

    @ActivityMethod
    CreateShipmentResult createShipment(CreateShipmentRequest request);

    @ActivityMethod
    GenerateShippingLabelResult generateLabel(GenerateShippingLabelRequest request);

    @ActivityMethod
    ConfirmShipmentResult confirmShipment(ConfirmShipmentRequest request);

    @ActivityMethod
    SelectRateResult selectRate(SelectRateRequest request);
}
