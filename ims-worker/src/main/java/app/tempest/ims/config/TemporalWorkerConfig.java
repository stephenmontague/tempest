package app.tempest.ims.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import app.tempest.ims.temporal.activities.impl.ImsActivitiesImpl;
import app.tempest.ims.temporal.nexus.ImsNexusServiceImpl;
import io.temporal.client.WorkflowClient;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import lombok.extern.slf4j.Slf4j;

/**
 * Runs the IMS worker on ims-tasks. It serves the IMS Nexus service and executes the Standalone Activities that back each
 * operation. Nexus endpoint tempest-ims targets this queue.
 */
@Slf4j
@Configuration
public class TemporalWorkerConfig {

    /** The queue this worker polls. Nexus endpoint tempest-ims targets this queue, so the two must match. */
    private static final String TASK_QUEUE = "ims-tasks";

    @Bean
    public WorkerFactory workerFactory(WorkflowClient workflowClient, ImsActivitiesImpl imsActivities) {
        WorkerFactory factory = WorkerFactory.newInstance(workflowClient);

        Worker worker = factory.newWorker(TASK_QUEUE);

        worker.registerNexusServiceImplementation(new ImsNexusServiceImpl());

        worker.registerActivitiesImplementations(imsActivities);

        log.info("Starting IMS worker - namespace: {}, taskQueue: {}", workflowClient.getOptions().getNamespace(), TASK_QUEUE);

        factory.start();

        return factory;
    }
}
