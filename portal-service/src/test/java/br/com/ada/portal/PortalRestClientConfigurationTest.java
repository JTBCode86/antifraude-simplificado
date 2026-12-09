package br.com.ada.portal;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class PortalRestClientConfigurationTest {
    @Test
    void createsClientsForBothServicesAndManagementEndpoints() {
        PortalRestClientConfiguration configuration = new PortalRestClientConfiguration();
        RestClient.Builder builder = RestClient.builder();

        assertNotNull(configuration.transactionRestClient(builder, "http://transaction:8081"));
        assertNotNull(configuration.analysisRestClient(builder, "http://analysis:8082"));
        assertNotNull(configuration.transactionManagementClient(builder, "http://transaction:8181"));
        assertNotNull(configuration.analysisManagementClient(builder, "http://analysis:8182"));
    }
}
