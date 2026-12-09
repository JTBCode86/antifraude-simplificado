package br.com.ada.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PortalOperationsControllerTest {
    @Mock
    private PortalHealthService healthService;
    @Mock
    private KafkaEventService kafkaEventService;
    @Mock
    private RedisCacheService redisCacheService;
    @Mock
    private IdempotencyDemoService idempotencyDemoService;

    @Test
    void delegatesPortalOperationsToServices() {
        PortalHealthResponse health = new PortalHealthResponse("UP", null, List.of());
        KafkaEventResponse event = new KafkaEventResponse("key", "value", 0, 1, null);
        RedisCacheStatus redis = new RedisCacheStatus("UP", 2, "1 MB");
        TransactionProxyController.TransactionRequest request =
                new TransactionProxyController.TransactionRequest(null, "Loja teste");
        IdempotencyDemoResponse demo = new IdempotencyDemoResponse(null, 2, 1, "APPROVED", "ok");
        when(healthService.check()).thenReturn(health);
        when(kafkaEventService.findRecent(5)).thenReturn(List.of(event));
        when(redisCacheService.inspect()).thenReturn(redis);
        when(idempotencyDemoService.run(request)).thenReturn(demo);
        PortalOperationsController controller = new PortalOperationsController(
                healthService, kafkaEventService, redisCacheService, idempotencyDemoService);

        assertEquals(health, controller.health());
        assertEquals(List.of(event), controller.recentKafkaEvents(5));
        assertEquals(redis, controller.redis());
        assertEquals(demo, controller.demonstrateIdempotency(request));
        verify(healthService).check();
        verify(kafkaEventService).findRecent(5);
        verify(redisCacheService).inspect();
        verify(idempotencyDemoService).run(request);
    }
}
