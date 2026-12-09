package br.com.ada.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AnalysisResultTest {
    @Test
    void exposesPersistedAnalysisFields() {
        UUID id = UUID.randomUUID();
        BigDecimal amount = new BigDecimal("125.50");
        Instant analyzedAt = Instant.parse("2026-12-01T10:00:00Z");
        AnalysisResult result = new AnalysisResult(
                id, amount, "Loja teste", "APPROVED", "Dentro do limite", analyzedAt);

        assertEquals(id, result.getTransactionId());
        assertEquals(amount, result.getAmount());
        assertEquals("Loja teste", result.getMerchant());
        assertEquals("APPROVED", result.getStatus());
        assertEquals("Dentro do limite", result.getReason());
        assertEquals(analyzedAt, result.getAnalyzedAt());
    }
}
