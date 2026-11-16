package app.tempest.wms.config;

import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import app.tempest.common.nexus.ImsNexusService;
import app.tempest.common.nexus.NexusEndpoints;
import app.tempest.common.nexus.OmsNexusService;
import app.tempest.common.nexus.SmsNexusService;
import app.tempest.common.temporal.TaskQueues;
import app.tempest.wms.temporal.activities.impl.UpdateWaveStatusActivityImpl;
import app.tempest.wms.temporal.activities.impl.WmsActivitiesImpl;
import app.tempest.wms.temporal.workflow.impl.WaveExecutionWorkflowImpl;
import io.temporal.client.WorkflowClient;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import io.temporal.worker.WorkflowImplementationOptions;
import io.temporal.workflow.NexusServiceOptions;
import lombok.extern.slf4j.Slf4j;

/**
 * Runs the WMS worker on wms-tasks. It hosts the wave workflow and WMS's own activities. The workflow calls IMS, OMS and SMS
 * through Nexus; this is the one place that says which endpoint serves each service contract.
 */
@Slf4j
@Configuration
public class TemporalWorkerConfig {

    @Bean
    public WorkerFactory workerFactory(
            WorkflowClient workflowClient,
            WmsActivitiesImpl wmsActivities,
            UpdateWaveStatusActivityImpl updateWaveStatusActivity) {
        WorkerFactory factory = WorkerFactory.newInstance(workflowClient);

        Worker worker = factory.newWorker(TaskQueues.WMS);

        worker.registerWorkflowImplementationTypes(nexusEndpointOptions(), WaveExecutionWorkflowImpl.class);

        worker.registerActivitiesImplementations(wmsActivities, updateWaveStatusActivity);

        log.info("Starting WMS worker - namespace: {}, taskQueue: {}", workflowClient.getOptions().getNamespace(), TaskQueues.WMS);

        factory.start();

        return factory;
    }

    /** Maps each Nexus service contract (keyed by its service name, the interface's simple name) to the endpoint that serves it. */
    private static WorkflowImplementationOptions nexusEndpointOptions() {
        Map<String, NexusServiceOptions> endpointsByService = Map.of(
                ImsNexusService.class.getSimpleName(), endpoint(NexusEndpoints.IMS),
                OmsNexusService.class.getSimpleName(), endpoint(NexusEndpoints.OMS),
                SmsNexusService.class.getSimpleName(), endpoint(NexusEndpoints.SMS));

        return WorkflowImplementationOptions.newBuilder().setNexusServiceOptions(endpointsByService).build();
    }

    private static NexusServiceOptions endpoint(String endpointName) {
        return NexusServiceOptions.newBuilder().setEndpoint(endpointName).build();
    }
}
