package app.tempest.sms.temporal.activities.impl;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Component;

import app.tempest.common.dto.CarrierRateDTO;
import app.tempest.common.dto.requests.FetchRatesRequest;
import app.tempest.common.dto.results.FetchRatesResult;
import app.tempest.sms.temporal.activities.FetchFedExRatesActivity;
import io.temporal.activity.Activity;
import io.temporal.failure.ApplicationFailure;
import lombok.extern.slf4j.Slf4j;

/**
 * Returns canned FedEx shipping rates for the demo. Internal to SMS: the SMS Nexus handler starts it as a Standalone Activity on
 * the sms-tasks queue. It fails its first 4 attempts on purpose and succeeds on the 5th, to show Temporal retrying a flaky carrier
 * API.
 */
@Slf4j
@Component
public class FetchFedExRatesActivityImpl implements FetchFedExRatesActivity {

    private static final long SIMULATED_RESPONSE_TIME_MILLIS = 500;
    private static final int SUCCEED_ON_ATTEMPT = 5;
    private static final String TEMPORARY_FAILURE_TYPE = "FedExTemporaryError";

    @Override
    public FetchRatesResult fetchFedExRates(FetchRatesRequest request) {
        int attempt = Activity.getExecutionContext().getInfo().getAttempt();

        log.info(
                "Fetching FedEx rates - attempt: {}, tenantId: {}, shipmentId: {}, orderId: {}",
                attempt,
                request.getTenantId(),
                request.getShipmentId(),
                request.getOrderId());

        // Simulate the carrier API's response time.
        try {
            Thread.sleep(SIMULATED_RESPONSE_TIME_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        if (attempt < SUCCEED_ON_ATTEMPT) {
            String errorMessage = String.format(
                    "FedEx API temporarily unavailable (attempt %d of %d) - shipmentId: %d",
                    attempt,
                    SUCCEED_ON_ATTEMPT,
                    request.getShipmentId());

            log.warn(errorMessage);

            throw ApplicationFailure.newFailure(errorMessage, TEMPORARY_FAILURE_TYPE);
        }

        log.info("FedEx rates fetched successfully on attempt {} - shipmentId: {}", attempt, request.getShipmentId());

        List<CarrierRateDTO> rates = List.of(
                CarrierRateDTO.builder()
                        .carrier("FedEx")
                        .serviceLevel("Express")
                        .price(new BigDecimal("15.00"))
                        .estimatedDelivery("1-2 business days")
                        .build(),
                CarrierRateDTO.builder()
                        .carrier("FedEx")
                        .serviceLevel("Ground")
                        .price(new BigDecimal("7.99"))
                        .estimatedDelivery("4-6 business days")
                        .build());

        return FetchRatesResult.builder().shipmentId(request.getShipmentId()).rates(rates).build();
    }
}
