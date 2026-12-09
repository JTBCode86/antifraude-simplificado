package br.com.ada.transactions;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.springframework.amqp.core.Binding;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;

class RabbitConfigurationTest {
    @Test
    void declaresSameDeadLetterDestinationAsConsumer() {
        RabbitConfiguration configuration = new RabbitConfiguration();
        Queue queue = configuration.transactionsQueue("transactions.queue");
        Queue deadLetterQueue = configuration.transactionsDeadLetterQueue("transactions.queue");

        assertTrue(queue.isDurable());
        assertEquals("", queue.getArguments().get("x-dead-letter-exchange"));
        assertEquals("transactions.queue.dlq", queue.getArguments().get("x-dead-letter-routing-key"));
        assertEquals("transactions.queue.dlq", deadLetterQueue.getName());
        assertTrue(deadLetterQueue.isDurable());

        TopicExchange exchange = configuration.transactionsExchange("transactions.exchange");
        Binding binding = configuration.transactionsBinding(queue, exchange, "transactions.received");
        assertEquals("transactions.exchange", exchange.getName());
        assertEquals("transactions.queue", binding.getDestination());
        assertEquals("transactions.exchange", binding.getExchange());
        assertEquals("transactions.received", binding.getRoutingKey());
    }
}
