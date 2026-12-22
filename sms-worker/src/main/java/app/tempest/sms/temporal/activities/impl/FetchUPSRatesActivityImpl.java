package app.tempest.sms.temporal.activities.impl;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Component;

import app.tempest.common.dto.CarrierRateDTO;
import app.tempest.common.dto.requests.FetchRatesRequest;
import app.tempest.common.dto.results.FetchRatesResult;
import app.tempest.sms.temporal.activities.FetchUPSRatesActivity;
import io.temporal.activity.Activity;
import lombok.extern.slf4j.Slf4j;

/**
 * Returns canned UPS shipping rates for the demo. Internal to SMS: the SMS Nexus handler starts it as a Standalone Activity on
 * the sms-tasks queue.
 */
@Slf4j
@Component
public class FetchUPSRatesActivityImpl implements FetchUPSRatesActivity {

    private static final long SIMULATED_RESPONSE_TIME_MILLIS = 500;

    @Override
    public FetchRatesResult fetchUPSRates(FetchRatesRequest request) {
        int attempt = Activity.getExecutionContext().getInfo().getAttempt();

        log.info(
                "Fetching UPS rates - attempt: {}, tenantId: {}, shipmentId: {}, orderId: {}",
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
                        .carrier("UPS")
                        .serviceLevel("Ground")
                        .price(new BigDecimal("8.50"))
                        .estimatedDelivery("3-5 business days")
                        .build(),
                CarrierRateDTO.builder()
                        .carrier("UPS")
                        .serviceLevel("2nd Day Air")
                        .price(new BigDecimal("18.75"))
                        .estimatedDelivery("2 business days")
                        .build());

        log.info("UPS rates fetched successfully - shipmentId: {}", request.getShipmentId());

        return FetchRatesResult.builder().shipmentId(request.getShipmentId()).rates(rates).build();
    }
}
