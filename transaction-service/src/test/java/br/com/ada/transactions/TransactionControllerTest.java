package br.com.ada.transactions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class TransactionControllerTest {
    @Mock
    private TransactionService service;

    @Test
    void delegatesCreateAndRecentQueries() {
        TransactionRequest request = new TransactionRequest(new BigDecimal("125.00"), "Loja teste");
        TransactionResponse created = new TransactionResponse(UUID.randomUUID(), "RECEIVED");
        when(service.create(request)).thenReturn(created);
        TransactionStatusResponse recent = status();
        when(service.findRecent()).thenReturn(List.of(recent));
        TransactionController controller = new TransactionController(service);

        assertEquals(created, controller.create(request));
        assertEquals(List.of(recent), controller.findRecent());
        verify(service).create(request);
        verify(service).findRecent();
    }

    @Test
    void findStatusReturnsTransactionOrNotFound() {
        UUID id = UUID.randomUUID();
        TransactionStatusResponse response = status();
        when(service.findStatus(id)).thenReturn(Optional.of(response));
        TransactionController controller = new TransactionController(service);
        assertEquals(response, controller.findStatus(id));

        when(service.findStatus(id)).thenReturn(Optional.empty());
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> controller.findStatus(id));
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void decideReviewMapsMissingAndInvalidStateToHttpStatuses() {
        UUID id = UUID.randomUUID();
        ManualReviewRequest request = new ManualReviewRequest(
                ManualReviewDecision.APPROVED, "Operadora", "Compra validada");
        TransactionStatusResponse response = status();
        when(service.decideReview(id, request)).thenReturn(response);
        TransactionController controller = new TransactionController(service);
        assertEquals(response, controller.decideReview(id, request));

        doThrow(new IllegalArgumentException()).when(service).decideReview(id, request);
        assertEquals(HttpStatus.NOT_FOUND, assertThrows(
                ResponseStatusException.class, () -> controller.decideReview(id, request)).getStatusCode());

        doThrow(new IllegalStateException("Not reviewable")).when(service).decideReview(id, request);
        assertEquals(HttpStatus.CONFLICT, assertThrows(
                ResponseStatusException.class, () -> controller.decideReview(id, request)).getStatusCode());
    }

    private TransactionStatusResponse status() {
        return new TransactionStatusResponse(
                UUID.randomUUID(), new BigDecimal("125.00"), "Loja teste", "RECEIVED",
                null, null, Instant.parse("2026-12-01T10:00:00Z"), null, null, null, null, null);
    }
}
