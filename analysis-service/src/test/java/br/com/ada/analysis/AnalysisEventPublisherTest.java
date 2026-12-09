package br.com.ada.analysis;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

@ExtendWith(MockitoExtension.class)
class AnalysisEventPublisherTest {
    @Mock
    private KafkaTemplate<String, AnalysisCompleted> kafkaTemplate;

    @Test
    void publishLogsSuccessfulSend() {
        AnalysisCompleted event = event();
        CompletableFuture<SendResult<String, AnalysisCompleted>> future = new CompletableFuture<>();
        when(kafkaTemplate.send("analysis.completed", event.transactionId().toString(), event))
                .thenReturn(future);
        AnalysisEventPublisher publisher = new AnalysisEventPublisher(kafkaTemplate, "analysis.completed");

        publisher.publish(event);

        SendResult<String, AnalysisCompleted> result = mock();
        RecordMetadata metadata = mock();
        when(result.getRecordMetadata()).thenReturn(metadata);
        when(metadata.offset()).thenReturn(12L);
        future.complete(result);

        verify(kafkaTemplate).send(
                eq("analysis.completed"), eq(event.transactionId().toString()), eq(event));
    }

    @Test
    void publishHandlesFailedSend() {
        AnalysisCompleted event = event();
        when(kafkaTemplate.send("analysis.completed", event.transactionId().toString(), event))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")));

        new AnalysisEventPublisher(kafkaTemplate, "analysis.completed").publish(event);

        verify(kafkaTemplate).send(
                eq("analysis.completed"), eq(event.transactionId().toString()), eq(event));
    }

    private AnalysisCompleted event() {
        return new AnalysisCompleted(
                UUID.randomUUID(),
                new BigDecimal("125.00"),
                "Loja teste",
                "APPROVED",
                "Dentro do limite",
                Instant.parse("2026-12-01T10:00:00Z"));
    }
}
