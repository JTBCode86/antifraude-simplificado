package br.com.ada.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.PartitionInfo;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

class KafkaEventServiceTest {
    @Test
    void returnsEmptyWhenTopicHasNoPartitions() {
        try (MockedConstruction<KafkaConsumer> consumers = mockConstruction(
                KafkaConsumer.class,
                (consumer, context) -> when(consumer.partitionsFor("events", Duration.ofSeconds(3)))
                        .thenReturn(List.of()))) {
            assertTrue(new KafkaEventService("localhost:9092", "events").findRecent(10).isEmpty());
            assertEquals(1, consumers.constructed().size());
        }
    }

    @Test
    void readsRecentRecordsFromAssignedPartitionsAndHonorsLimit() {
        TopicPartition partition = new TopicPartition("events", 0);
        ConsumerRecords<String, String> records = new ConsumerRecords<>(Map.of(
                partition,
                List.of(
                        new org.apache.kafka.clients.consumer.ConsumerRecord<>(
                                "events", 0, 3L, "first", "older"),
                        new org.apache.kafka.clients.consumer.ConsumerRecord<>(
                                "events", 0, 4L, "second", "newer"))));
        AtomicBoolean polled = new AtomicBoolean();
        try (MockedConstruction<KafkaConsumer> consumers = mockConstruction(
                KafkaConsumer.class,
                (consumer, context) -> {
                    when(consumer.partitionsFor("events", Duration.ofSeconds(3)))
                            .thenReturn(List.of(new PartitionInfo("events", 0, null, null, null)));
                    when(consumer.beginningOffsets(anyCollection(), eq(Duration.ofSeconds(3))))
                            .thenReturn(Map.of(partition, 2L));
                    when(consumer.endOffsets(anyCollection(), eq(Duration.ofSeconds(3))))
                            .thenReturn(Map.of(partition, 5L));
                    when(consumer.position(partition)).thenAnswer(invocation -> polled.get() ? 5L : 2L);
                    when(consumer.poll(any(Duration.class))).thenAnswer(invocation -> {
                        polled.set(true);
                        return records;
                    });
                })) {
            List<KafkaEventResponse> events =
                    new KafkaEventService("localhost:9092", "events").findRecent(1);

            assertEquals(1, events.size());
            assertEquals("first", events.get(0).key());
            assertEquals("older", events.get(0).value());
            assertEquals(3L, events.get(0).offset());
            assertEquals(0, events.get(0).partition());
            assertEquals(1, consumers.constructed().size());
        }
    }
}
