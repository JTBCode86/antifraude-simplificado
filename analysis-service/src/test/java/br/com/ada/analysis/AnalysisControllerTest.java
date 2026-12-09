package br.com.ada.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class AnalysisControllerTest {
    @Mock
    private AnalysisService service;

    @Test
    void findByTransactionIdReturnsAnalysis() {
        UUID transactionId = UUID.randomUUID();
        AnalysisResponse response = new AnalysisResponse(
                transactionId, null, null, "APPROVED", null, null);
        when(service.findByTransactionId(transactionId)).thenReturn(response);

        assertEquals(response, new AnalysisController(service).findByTransactionId(transactionId));
        verify(service).findByTransactionId(transactionId);
    }

    @Test
    void findByTransactionIdReturnsNotFoundWhenAnalysisIsMissing() {
        UUID transactionId = UUID.randomUUID();
        when(service.findByTransactionId(transactionId)).thenReturn(null);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> new AnalysisController(service).findByTransactionId(transactionId));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void countByTransactionIdReturnsCountWithTransactionId() {
        UUID transactionId = UUID.randomUUID();
        when(service.countByTransactionId(transactionId)).thenReturn(2L);

        AnalysisController.IdempotencyCountResponse response =
                new AnalysisController(service).countByTransactionId(transactionId);

        assertEquals(transactionId, response.transactionId());
        assertEquals(2L, response.count());
        verify(service).countByTransactionId(transactionId);
    }
}
