package br.com.ada.transactions;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TransactionEntityTest {
    @Test
    void retainsIdentityAndRecordsAnalysisAndManualDecision() {
        UUID id = UUID.randomUUID();
        BigDecimal amount = new BigDecimal("1250.00");
        Instant createdAt = Instant.parse("2026-12-01T10:00:00Z");
        Instant analyzedAt = createdAt.plusSeconds(5);
        Instant reviewedAt = createdAt.plusSeconds(10);
        Transaction transaction = new Transaction(id, amount, "Loja teste", createdAt);

        assertEquals(id, transaction.getId());
        assertEquals(amount, transaction.getAmount());
        assertEquals("Loja teste", transaction.getMerchant());
        assertEquals(createdAt, transaction.getCreatedAt());
        assertEquals("RECEIVED", transaction.getStatus());
        assertEquals(null, transaction.getAnalysisStatus());
        assertEquals(null, transaction.getAnalysisReason());
        assertEquals(null, transaction.getAnalyzedAt());
        assertEquals(null, transaction.getManualDecision());
        assertEquals(null, transaction.getReviewedBy());
        assertEquals(null, transaction.getReviewReason());
        assertEquals(null, transaction.getReviewedAt());

        transaction.completeAnalysis(new AnalysisCompleted(
                id, amount, "Loja teste", "REVIEW", "Valor acima do limite", analyzedAt));
        transaction.decideReview(
                new ManualReviewRequest(ManualReviewDecision.REJECTED, " Ana ", " Não reconhecida "),
                reviewedAt);

        assertEquals("ANALYZED", transaction.getStatus());
        assertEquals("REVIEW", transaction.getAnalysisStatus());
        assertEquals("Valor acima do limite", transaction.getAnalysisReason());
        assertEquals(analyzedAt, transaction.getAnalyzedAt());
        assertEquals("REJECTED", transaction.getManualDecision());
        assertEquals("Ana", transaction.getReviewedBy());
        assertEquals("Não reconhecida", transaction.getReviewReason());
        assertEquals(reviewedAt, transaction.getReviewedAt());
    }
}
