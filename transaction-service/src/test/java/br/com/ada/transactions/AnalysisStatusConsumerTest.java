package br.com.ada.transactions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

@ExtendWith(MockitoExtension.class)
class AnalysisStatusConsumerTest {
    @Mock
    private TransactionService service;

    @Test
    void deserializesAndAppliesAnalysisEvent() throws Exception {
        UUID id = UUID.randomUUID();
        ObjectMapper mapper = Jackson2ObjectMapperBuilder.json()
                .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
        AnalysisStatusConsumer consumer = new AnalysisStatusConsumer(mapper, service);

        consumer.receive("""
                {"transactionId":"%s","amount":125.00,"merchant":"Loja teste",
                 "status":"APPROVED","reason":"Dentro do limite","analyzedAt":"2026-12-01T10:00:00Z"}
                """.formatted(id));

        ArgumentCaptor<AnalysisCompleted> event = ArgumentCaptor.forClass(AnalysisCompleted.class);
        verify(service).completeAnalysis(event.capture());
        assertEquals(id, event.getValue().transactionId());
        assertEquals(new BigDecimal("125.00"), event.getValue().amount());
        assertEquals(Instant.parse("2026-12-01T10:00:00Z"), event.getValue().analyzedAt());
    }
}
