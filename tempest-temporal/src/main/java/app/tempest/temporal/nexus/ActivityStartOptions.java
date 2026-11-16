package app.tempest.temporal.nexus;

import java.time.Duration;

import io.temporal.client.StartActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.nexus.TemporalOperationStartContext;

/**
 * Builds the options for a Standalone Activity that backs a Nexus operation.
 *
 * <p>The activity id is derived from the Nexus request id. A retried Nexus start request carries the same request id, so a retry
 * lands on the activity that is already running instead of starting a second one. The task queue is left unset, so the activity
 * runs on the queue the Nexus operation arrived on: the owning service's own queue.
 */
public final class ActivityStartOptions {

    private static final Duration START_TO_CLOSE = Duration.ofSeconds(30);

    private static final RetryOptions DEFAULT_RETRY = RetryOptions.newBuilder()
            .setMaximumAttempts(5)
            .setInitialInterval(Duration.ofSeconds(1))
            .setBackoffCoefficient(2.0)
            .build();

    /** Carrier APIs are flaky (the FedEx simulation fails 4 times on purpose), so rate fetches retry longer and back off gently. */
    private static final RetryOptions CARRIER_RETRY = RetryOptions.newBuilder()
            .setMaximumAttempts(10)
            .setInitialInterval(Duration.ofSeconds(1))
            .setBackoffCoefficient(1.5)
            .build();

    private ActivityStartOptions() {
    }

    /** Options for an ordinary operation: 30s per attempt, up to 5 attempts. */
    public static StartActivityOptions forRequest(String idPrefix, TemporalOperationStartContext context) {
        return build(idPrefix, context, DEFAULT_RETRY);
    }

    /** Options for a carrier rate fetch: 30s per attempt, up to 10 attempts. */
    public static StartActivityOptions forCarrierRequest(String idPrefix, TemporalOperationStartContext context) {
        return build(idPrefix, context, CARRIER_RETRY);
    }

    private static StartActivityOptions build(String idPrefix, TemporalOperationStartContext context, RetryOptions retryOptions) {
        return StartActivityOptions.newBuilder()
                .setId(idPrefix + "-" + context.getRequestId())
                .setStartToCloseTimeout(START_TO_CLOSE)
                .setRetryOptions(retryOptions)
                .build();
    }
}
