package br.com.ada.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TransactionApiClientTest {
    @Test
    void mapsTransactionOperationsToServiceEndpoints() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://transaction");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TransactionApiClient client = new TransactionApiClient(builder.build());
        UUID id = UUID.randomUUID();

        server.expect(requestTo("http://transaction/api/transacoes"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("[{\"id\":\"" + id + "\"}]", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://transaction/api/transacoes"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"id\":\"" + id + "\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://transaction/api/transacoes/" + id + "/status"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"status\":\"ANALYZED\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://transaction/api/transacoes/" + id + "/review-decision"))
                .andExpect(method(HttpMethod.PUT))
                .andRespond(withSuccess("{\"manualDecision\":\"APPROVED\"}", MediaType.APPLICATION_JSON));

        assertEquals(id.toString(), client.findRecent().get(0).path("id").asText());
        assertEquals(id.toString(), client.create(
                new TransactionProxyController.TransactionRequest(new BigDecimal("125.00"), "Loja"))
                .path("id").asText());
        assertEquals("ANALYZED", client.findStatus(id).path("status").asText());
        assertEquals("APPROVED", client.decideReview(id,
                new TransactionProxyController.ReviewDecisionRequest("APPROVED", "Ana", "Validada"))
                .path("manualDecision").asText());
        server.verify();
    }
}
