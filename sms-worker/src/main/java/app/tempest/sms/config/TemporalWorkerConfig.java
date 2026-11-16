package app.tempest.sms.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import app.tempest.common.temporal.TaskQueues;
import app.tempest.sms.temporal.activities.impl.FetchFedExRatesActivityImpl;
import app.tempest.sms.temporal.activities.impl.FetchUPSRatesActivityImpl;
import app.tempest.sms.temporal.activities.impl.FetchUSPSRatesActivityImpl;
import app.tempest.sms.temporal.activities.impl.SmsActivitiesImpl;
import app.tempest.sms.temporal.nexus.SmsNexusServiceImpl;
import io.temporal.client.WorkflowClient;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import lombok.extern.slf4j.Slf4j;

/**
 * Runs the SMS worker on sms-tasks. It serves the SMS Nexus service and executes the Standalone Activities that back each
 * operation, including the three carrier rate fetches. Nexus endpoint tempest-sms targets this queue.
 */
@Slf4j
@Configuration
public class TemporalWorkerConfig {

    @Bean
    public WorkerFactory workerFactory(
            WorkflowClient workflowClient,
            SmsActivitiesImpl smsActivities,
            FetchUSPSRatesActivityImpl fetchUSPSRatesActivity,
            FetchUPSRatesActivityImpl fetchUPSRatesActivity,
            FetchFedExRatesActivityImpl fetchFedExRatesActivity) {
        WorkerFactory factory = WorkerFactory.newInstance(workflowClient);

        Worker worker = factory.newWorker(TaskQueues.SMS);

        worker.registerNexusServiceImplementation(new SmsNexusServiceImpl());

        worker.registerActivitiesImplementations(smsActivities, fetchUSPSRatesActivity, fetchUPSRatesActivity, fetchFedExRatesActivity);

        log.info("Starting SMS worker - namespace: {}, taskQueue: {}", workflowClient.getOptions().getNamespace(), TaskQueues.SMS);

        factory.start();

        return factory;
    }
}
