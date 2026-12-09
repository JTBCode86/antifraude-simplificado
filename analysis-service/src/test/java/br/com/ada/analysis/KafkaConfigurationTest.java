package br.com.ada.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;

class KafkaConfigurationTest {
    @Test
    void declaresSinglePartitionAnalysisTopic() {
        NewTopic topic = new KafkaConfiguration().analysisCompletedTopic("analysis.completed");

        assertEquals("analysis.completed", topic.name());
        assertEquals(1, topic.numPartitions());
        assertEquals(1, topic.replicationFactor());
    }
}
