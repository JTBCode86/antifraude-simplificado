package br.com.ada.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AnalysisApiClientTest {
    @Test
    void mapsAnalysisQueriesToServiceEndpoints() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://analysis");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AnalysisApiClient client = new AnalysisApiClient(builder.build());
        UUID id = UUID.randomUUID();

        server.expect(requestTo("http://analysis/api/analises/" + id))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"status\":\"APPROVED\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://analysis/api/analises/" + id + "/idempotency-count"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"count\":1}", MediaType.APPLICATION_JSON));

        assertEquals("APPROVED", client.findByTransactionId(id).path("status").asText());
        assertEquals(1, client.countByTransactionId(id).path("count").asInt());
        server.verify();
    }
}
