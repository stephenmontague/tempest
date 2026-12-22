package app.tempest.sms.temporal.activities;

import app.tempest.sms.temporal.nexus.contract.FetchRatesRequest;
import app.tempest.sms.temporal.nexus.contract.FetchRatesResult;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

/**
 * Fetches FedEx shipping rates. Internal to SMS: reached through the SMS Nexus service, whose handler starts it as a Standalone
 * Activity on the sms-tasks queue.
 * Fails its first 4 attempts on purpose, to show Temporal retrying a flaky carrier API.
 */
@ActivityInterface
public interface FetchFedExRatesActivity {

    @ActivityMethod
    FetchRatesResult fetchFedExRates(FetchRatesRequest request);
}
