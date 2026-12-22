package app.tempest.temporal.config;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.SSLException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import io.grpc.Metadata;
import io.grpc.stub.MetadataUtils;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowClientOptions;
import io.temporal.serviceclient.SimpleSslContextBuilder;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;

/**
 * Temporal client configuration. Supports three authentication modes:
 * 1. Local development (no auth) - default
 * 2. API Key authentication (for Temporal Cloud)
 * 3. mTLS certificate authentication (for Temporal Cloud)
 *
 * Lives in the tempest-temporal library, which only the worker apps depend on — so the REST API app never gets a Temporal connection
 * (no role flag needed).
 */
@Configuration
public class TemporalConfig {

    private static final Logger log = LoggerFactory.getLogger(TemporalConfig.class);

    // Temporal Cloud authorization header for API key
    private static final Metadata.Key<String> AUTHORIZATION_HEADER = Metadata.Key.of("Authorization", Metadata.ASCII_STRING_MARSHALLER);

    @Value("${temporal.address:localhost:7233}")
    private String temporalAddress;

    @Value("${temporal.namespace:default}")
    private String temporalNamespace;

    @Value("${temporal.api-key:}")
    private String temporalApiKey;

    @Value("${temporal.client.cert:}")
    private String clientCert;

    @Value("${temporal.client.key:}")
    private String clientKey;

    @Bean
    public WorkflowServiceStubs workflowServiceStubs() {
        WorkflowServiceStubsOptions.Builder optionsBuilder = WorkflowServiceStubsOptions.newBuilder().setTarget(temporalAddress);

        // API key authentication is checked first (preferred for Temporal Cloud), then mTLS; with neither, connect without auth.
        if (StringUtils.hasText(temporalApiKey)) {
            log.info("Configuring Temporal with API Key authentication");

            configureApiKeyAuth(optionsBuilder);
        } else if (StringUtils.hasText(clientCert) && StringUtils.hasText(clientKey)) {
            log.info("Configuring Temporal with mTLS certificate authentication");

            configureMtlsAuth(optionsBuilder);
        } else {
            log.info("Configuring Temporal for local development (no authentication)");
        }

        return WorkflowServiceStubs.newServiceStubs(optionsBuilder.build());
    }

    /**
     * Configure API Key authentication for Temporal Cloud. Uses a Bearer token in the Authorization header over TLS.
     */
    private void configureApiKeyAuth(WorkflowServiceStubsOptions.Builder optionsBuilder) {
        try {
            optionsBuilder.setSslContext(SimpleSslContextBuilder.noKeyOrCertChain().build());
        } catch (SSLException e) {
            log.error("Failed to configure TLS for Temporal", e);
            throw new IllegalStateException("Failed to configure TLS for Temporal", e);
        }

        Metadata metadata = new Metadata();
        metadata.put(AUTHORIZATION_HEADER, "Bearer " + temporalApiKey);

        optionsBuilder.setChannelInitializer(channel -> channel.intercept(MetadataUtils.newAttachHeadersInterceptor(metadata)));
    }

    /**
     * Configure mTLS certificate authentication for Temporal Cloud.
     */
    private void configureMtlsAuth(WorkflowServiceStubsOptions.Builder optionsBuilder) {
        ByteArrayInputStream certStream = new ByteArrayInputStream(clientCert.getBytes(StandardCharsets.UTF_8));
        ByteArrayInputStream keyStream = new ByteArrayInputStream(clientKey.getBytes(StandardCharsets.UTF_8));

        try {
            optionsBuilder.setSslContext(SimpleSslContextBuilder.forPKCS8(certStream, keyStream).build());
        } catch (SSLException e) {
            throw new IllegalStateException("Failed to configure mTLS for Temporal", e);
        }
    }

    @Bean
    public WorkflowClient workflowClient(WorkflowServiceStubs serviceStubs) {
        WorkflowClientOptions options = WorkflowClientOptions.newBuilder().setNamespace(temporalNamespace).build();

        return WorkflowClient.newInstance(serviceStubs, options);
    }
}
