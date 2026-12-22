package app.tempest.wms.config;

/**
 * Nexus endpoint names. Each endpoint routes to one service's namespace and
 * task queue, and is created by
 * scripts/temporal-setup.sh. Callers only know these names, never the target
 * namespace or queue.
 */
public final class NexusEndpoints {

    /** Routes to namespace tempest-ims, task queue ims-tasks. */
    public static final String IMS = "tempest-ims";

    /** Routes to namespace tempest-oms, task queue oms-tasks. */
    public static final String OMS = "tempest-oms";

    /** Routes to namespace tempest-sms, task queue sms-tasks. */
    public static final String SMS = "tempest-sms";

    private NexusEndpoints() {
    }
}
