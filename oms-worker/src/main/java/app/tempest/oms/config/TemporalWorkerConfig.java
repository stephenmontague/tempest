package app.tempest.oms.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import app.tempest.oms.temporal.activities.impl.OmsActivitiesImpl;
import app.tempest.oms.temporal.nexus.OmsNexusServiceImpl;
import io.temporal.client.WorkflowClient;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import lombok.extern.slf4j.Slf4j;

/**
 * Runs the OMS worker on oms-tasks. It serves the OMS Nexus service and executes the Standalone Activities that back each
 * operation. Nexus endpoint tempest-oms targets this queue.
 */
@Slf4j
@Configuration
public class TemporalWorkerConfig {

    /** The queue this worker polls. Nexus endpoint tempest-oms targets this queue, so the two must match. */
    private static final String TASK_QUEUE = "oms-tasks";

    @Bean
    public WorkerFactory workerFactory(WorkflowClient workflowClient, OmsActivitiesImpl omsActivities) {
        WorkerFactory factory = WorkerFactory.newInstance(workflowClient);

        Worker worker = factory.newWorker(TASK_QUEUE);

        worker.registerNexusServiceImplementation(new OmsNexusServiceImpl());

        worker.registerActivitiesImplementations(omsActivities);

        log.info("Starting OMS worker - namespace: {}, taskQueue: {}", workflowClient.getOptions().getNamespace(), TASK_QUEUE);

        factory.start();

        return factory;
    }
}
