package br.com.ada.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TransactionProxyControllerTest {
    @Mock
    private TransactionApiClient transactionClient;
    @Mock
    private AnalysisApiClient analysisClient;

    @Test
    void delegatesTransactionAndAnalysisRequests() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        JsonNode response = mapper.readTree("{\"ok\":true}");
        UUID id = UUID.randomUUID();
        TransactionProxyController.TransactionRequest createRequest =
                new TransactionProxyController.TransactionRequest(new BigDecimal("125.00"), "Loja");
        TransactionProxyController.ReviewDecisionRequest reviewRequest =
                new TransactionProxyController.ReviewDecisionRequest("APPROVED", "Ana", "Validada");
        when(transactionClient.findRecent()).thenReturn(response);
        when(transactionClient.create(createRequest)).thenReturn(response);
        when(transactionClient.findStatus(id)).thenReturn(response);
        when(transactionClient.decideReview(id, reviewRequest)).thenReturn(response);
        when(analysisClient.findByTransactionId(id)).thenReturn(response);
        TransactionProxyController controller = new TransactionProxyController(transactionClient, analysisClient);

        assertEquals(response, controller.findRecent());
        assertEquals(response, controller.create(createRequest));
        assertEquals(response, controller.findStatus(id));
        assertEquals(response, controller.decideReview(id, reviewRequest));
        assertEquals(response, controller.findAnalysis(id));
        verify(transactionClient).findRecent();
        verify(transactionClient).create(createRequest);
        verify(transactionClient).findStatus(id);
        verify(transactionClient).decideReview(id, reviewRequest);
        verify(analysisClient).findByTransactionId(id);
    }
}
