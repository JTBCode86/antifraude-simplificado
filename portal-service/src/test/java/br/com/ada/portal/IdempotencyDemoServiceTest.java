package br.com.ada.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class IdempotencyDemoServiceTest {
    @Mock
    private TransactionApiClient transactionClient;

    @Mock
    private AnalysisApiClient analysisClient;

    @Mock
    private RabbitTemplate rabbitTemplate;

    @Test
    void runPublishesDuplicateEventsAndConfirmsOnePersistedAnalysis() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
        UUID transactionId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-11-14T12:00:00Z");
        stubTransaction(transactionId, createdAt, objectMapper);
        when(analysisClient.countByTransactionId(transactionId)).thenReturn(
                objectMapper.readTree("{\"count\":1}"));
        when(analysisClient.findByTransactionId(transactionId)).thenReturn(
                objectMapper.readTree("{\"status\":\"REVIEW\"}"));

        IdempotencyDemoService service = new IdempotencyDemoService(
                transactionClient,
                analysisClient,
                rabbitTemplate,
                objectMapper,
                "transactions.exchange",
                "transactions.received");

        IdempotencyDemoResponse response = service.run(
                new TransactionProxyController.TransactionRequest(
                        new BigDecimal("1250.00"),
                        "Loja teste"));

        assertEquals(transactionId, response.transactionId());
        assertEquals(2, response.duplicateMessagesPublished());
        assertEquals(1, response.analysisCount());
        assertEquals("REVIEW", response.analysisStatus());
        verify(rabbitTemplate, times(2))
                .convertAndSend(eq("transactions.exchange"), eq("transactions.received"), anyString());
    }

    @Test
    void retriesWhenAnalysisIsNotImmediatelyVisible() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
        UUID transactionId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-11-14T12:00:00Z");
        stubTransaction(transactionId, createdAt, objectMapper);
        when(analysisClient.countByTransactionId(transactionId))
                .thenReturn(objectMapper.readTree("{\"count\":0}"))
                .thenReturn(objectMapper.readTree("{\"count\":1}"));
        when(analysisClient.findByTransactionId(transactionId))
                .thenReturn(objectMapper.readTree("{\"status\":\"APPROVED\"}"));

        IdempotencyDemoResponse response = service(objectMapper).run(
                new TransactionProxyController.TransactionRequest(new BigDecimal("1250.00"), "Loja teste"));

        assertEquals(1, response.analysisCount());
        verify(analysisClient, times(2)).countByTransactionId(transactionId);
    }

    @Test
    void reportsGatewayTimeoutWhenDuplicateMessagesProduceMoreThanOneAnalysis() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
        UUID transactionId = UUID.randomUUID();
        stubTransaction(transactionId, Instant.parse("2026-11-14T12:00:00Z"), objectMapper);
        when(analysisClient.countByTransactionId(transactionId))
                .thenReturn(objectMapper.readTree("{\"count\":2}"));
        when(analysisClient.findByTransactionId(transactionId))
                .thenReturn(objectMapper.readTree("{\"status\":\"APPROVED\"}"));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service(objectMapper).run(
                        new TransactionProxyController.TransactionRequest(
                                new BigDecimal("1250.00"), "Loja teste")));

        assertEquals(HttpStatus.GATEWAY_TIMEOUT, exception.getStatusCode());
    }

    @Test
    void surfacesSerializationFailure() throws Exception {
        ObjectMapper objectMapper = org.mockito.Mockito.mock(ObjectMapper.class);
        UUID transactionId = UUID.randomUUID();
        stubTransaction(transactionId, Instant.parse("2026-11-14T12:00:00Z"),
                new ObjectMapper().findAndRegisterModules());
        doThrow(new JsonProcessingException("serialization failed") { })
                .when(objectMapper).writeValueAsString(any());

        assertThrows(IllegalStateException.class, () -> service(objectMapper).run(
                new TransactionProxyController.TransactionRequest(new BigDecimal("1250.00"), "Loja teste")));
        verifyNoRabbitPublish();
    }

    @Test
    void preservesInterruptWhenRetryWaitIsInterrupted() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
        UUID transactionId = UUID.randomUUID();
        stubTransaction(transactionId, Instant.parse("2026-11-14T12:00:00Z"), objectMapper);
        when(analysisClient.countByTransactionId(transactionId))
                .thenReturn(objectMapper.readTree("{\"count\":0}"));
        Thread.currentThread().interrupt();

        try {
            IllegalStateException exception = assertThrows(
                    IllegalStateException.class,
                    () -> service(objectMapper).run(
                            new TransactionProxyController.TransactionRequest(
                                    new BigDecimal("1250.00"), "Loja teste")));
            assertEquals("Idempotency demonstration interrupted", exception.getMessage());
            assertEquals(true, Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    private IdempotencyDemoService service(ObjectMapper objectMapper) {
        return new IdempotencyDemoService(
                transactionClient, analysisClient, rabbitTemplate, objectMapper,
                "transactions.exchange", "transactions.received");
    }

    private void stubTransaction(UUID transactionId, Instant createdAt, ObjectMapper objectMapper)
            throws Exception {
        when(transactionClient.create(any())).thenReturn(objectMapper.readTree(
                "{\"id\":\"" + transactionId + "\",\"status\":\"RECEIVED\"}"));
        when(transactionClient.findStatus(transactionId)).thenReturn(objectMapper.readTree(
                "{\"amount\":1250.00,\"merchant\":\"Loja teste\",\"createdAt\":\"" + createdAt + "\"}"));
    }

    private void verifyNoRabbitPublish() {
        org.mockito.Mockito.verifyNoInteractions(rabbitTemplate);
    }
}
