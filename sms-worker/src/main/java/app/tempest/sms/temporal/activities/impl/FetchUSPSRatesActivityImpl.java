package app.tempest.sms.temporal.activities.impl;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Component;

import app.tempest.common.dto.CarrierRateDTO;
import app.tempest.common.dto.requests.FetchRatesRequest;
import app.tempest.common.dto.results.FetchRatesResult;
import app.tempest.sms.temporal.activities.FetchUSPSRatesActivity;
import io.temporal.activity.Activity;
import lombok.extern.slf4j.Slf4j;

/**
 * Returns a canned USPS shipping rate for the demo. Internal to SMS: the SMS Nexus handler starts it as a Standalone Activity on
 * the sms-tasks queue.
 */
@Slf4j
@Component
public class FetchUSPSRatesActivityImpl implements FetchUSPSRatesActivity {

    private static final long SIMULATED_RESPONSE_TIME_MILLIS = 500;

    @Override
    public FetchRatesResult fetchUSPSRates(FetchRatesRequest request) {
        int attempt = Activity.getExecutionContext().getInfo().getAttempt();

        log.info(
                "Fetching USPS rates - attempt: {}, tenantId: {}, shipmentId: {}, orderId: {}",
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

        List<CarrierRateDTO> rates = List.of(
                CarrierRateDTO.builder()
                        .carrier("USPS")
                        .serviceLevel("Priority")
                        .price(new BigDecimal("6.25"))
                        .estimatedDelivery("2-3 business days")
                        .build());

        log.info("USPS rates fetched successfully - shipmentId: {}", request.getShipmentId());

        return FetchRatesResult.builder().shipmentId(request.getShipmentId()).rates(rates).build();
    }
}
