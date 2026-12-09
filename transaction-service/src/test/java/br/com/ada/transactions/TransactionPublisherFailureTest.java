package br.com.ada.transactions;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

class TransactionPublisherFailureTest {
    @Test
    void serializationFailureIsSurfacedWithoutPublishing() throws Exception {
        ObjectMapper objectMapper = mock();
        RabbitTemplate rabbitTemplate = mock();
        TransactionReceived event = new TransactionReceived(
                UUID.randomUUID(), new BigDecimal("125.00"), "Loja teste",
                Instant.parse("2026-12-01T10:00:00Z"));
        when(objectMapper.writeValueAsString(event))
                .thenThrow(new JsonProcessingException("serialization failed") { });

        TransactionPublisher publisher = new TransactionPublisher(
                rabbitTemplate, objectMapper, "transactions.exchange", "transactions.received");

        assertThrows(IllegalStateException.class, () -> publisher.publish(event));
        verify(rabbitTemplate, never()).convertAndSend(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString());
    }
}
