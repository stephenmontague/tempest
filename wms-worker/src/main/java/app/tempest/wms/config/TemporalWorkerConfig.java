package app.tempest.wms.config;

import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import app.tempest.wms.temporal.activities.impl.UpdateWaveStatusActivityImpl;
import app.tempest.wms.temporal.activities.impl.WmsActivitiesImpl;
import app.tempest.wms.temporal.nexus.ims.ImsNexusService;
import app.tempest.wms.temporal.nexus.oms.OmsNexusService;
import app.tempest.wms.temporal.nexus.sms.SmsNexusService;
import app.tempest.wms.temporal.workflow.impl.WaveExecutionWorkflowImpl;
import io.nexusrpc.ServiceDefinition;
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

    /** The queue this worker polls. The UI starts wave workflows on this queue, so the two must match. */
    private static final String TASK_QUEUE = "wms-tasks";

    @Bean
    public WorkerFactory workerFactory(
            WorkflowClient workflowClient,
            WmsActivitiesImpl wmsActivities,
            UpdateWaveStatusActivityImpl updateWaveStatusActivity) {
        WorkerFactory factory = WorkerFactory.newInstance(workflowClient);

        Worker worker = factory.newWorker(TASK_QUEUE);

        worker.registerWorkflowImplementationTypes(nexusEndpointOptions(), WaveExecutionWorkflowImpl.class);

        worker.registerActivitiesImplementations(wmsActivities, updateWaveStatusActivity);

        log.info("Starting WMS worker - namespace: {}, taskQueue: {}", workflowClient.getOptions().getNamespace(), TASK_QUEUE);

        factory.start();

        return factory;
    }

    /**
     * Maps each Nexus service to the endpoint that serves it. The map is keyed by the service name in the contract, such as
     * tempest.ims.v1.ImsNexusService, which the generated interface carries in its {@code @Service} annotation.
     */
    private static WorkflowImplementationOptions nexusEndpointOptions() {
        Map<String, NexusServiceOptions> endpointsByService = Map.of(
                serviceName(ImsNexusService.class), endpoint(NexusEndpoints.IMS),
                serviceName(OmsNexusService.class), endpoint(NexusEndpoints.OMS),
                serviceName(SmsNexusService.class), endpoint(NexusEndpoints.SMS));

        return WorkflowImplementationOptions.newBuilder().setNexusServiceOptions(endpointsByService).build();
    }

    private static String serviceName(Class<?> serviceInterface) {
        return ServiceDefinition.fromClass(serviceInterface).getName();
    }

    private static NexusServiceOptions endpoint(String endpointName) {
        return NexusServiceOptions.newBuilder().setEndpoint(endpointName).build();
    }
}
