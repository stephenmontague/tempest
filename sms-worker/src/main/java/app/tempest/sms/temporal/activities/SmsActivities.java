package app.tempest.sms.temporal.activities;

import app.tempest.sms.temporal.nexus.contract.ConfirmShipmentRequest;
import app.tempest.sms.temporal.nexus.contract.ConfirmShipmentResult;
import app.tempest.sms.temporal.nexus.contract.CreateShipmentRequest;
import app.tempest.sms.temporal.nexus.contract.CreateShipmentResult;
import app.tempest.sms.temporal.nexus.contract.GenerateShippingLabelRequest;
import app.tempest.sms.temporal.nexus.contract.GenerateShippingLabelResult;
import app.tempest.sms.temporal.nexus.contract.SelectRateRequest;
import app.tempest.sms.temporal.nexus.contract.SelectRateResult;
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
