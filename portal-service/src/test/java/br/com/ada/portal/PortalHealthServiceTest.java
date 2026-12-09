package br.com.ada.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.rabbitmq.client.Channel;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.DescribeClusterResult;
import org.apache.kafka.common.KafkaFuture;
import org.apache.kafka.common.Node;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.ChannelCallback;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class PortalHealthServiceTest {
    @Test
    void reportsAllDependenciesHealthy() throws Exception {
        TestClient transaction = client("transaction", """
                {"status":"UP","components":{"db":{"status":"UP"}}}
                """);
        TestClient analysis = client("analysis", """
                {"status":"UP","components":{"db":{"status":"UP"}}}
                """);
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        Channel channel = mock(Channel.class);
        when(channel.isOpen()).thenReturn(true);
        when(rabbit.execute(any(ChannelCallback.class))).thenAnswer(invocation -> {
            ChannelCallback<?> callback = invocation.getArgument(0);
            return callback.doInRabbit(channel);
        });
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        RedisConnection connection = mock(RedisConnection.class);
        when(connection.ping()).thenReturn("PONG");
        when(redis.execute(any(RedisCallback.class))).thenAnswer(invocation -> {
            RedisCallback<String> callback = invocation.getArgument(0);
            return callback.doInRedis(connection);
        });
        AdminClient admin = mock(AdminClient.class);
        DescribeClusterResult cluster = mock(DescribeClusterResult.class);
        KafkaFuture<Collection<Node>> nodes = mock();
        when(admin.describeCluster()).thenReturn(cluster);
        when(cluster.nodes()).thenReturn(nodes);
        when(nodes.get(3, TimeUnit.SECONDS)).thenReturn(List.of(new Node(1, "localhost", 9092)));
        try (MockedStatic<AdminClient> admins = mockStatic(AdminClient.class)) {
            admins.when(() -> AdminClient.create(anyMap())).thenReturn(admin);
            PortalHealthResponse response = service(
                    transaction.client(), analysis.client(), rabbit, redis).check();

            assertEquals("UP", response.status());
            assertTrue(response.components().stream().allMatch(component -> "UP".equals(component.status())));
            transaction.server().verify();
            analysis.server().verify();
        }
    }

    @Test
    void marksUnavailableDependenciesAndUnknownActuatorComponentsDown() throws Exception {
        TestClient transaction = clientWithServerError("transaction");
        TestClient analysis = client("analysis", """
                {"components":{"database":{},"malformed":"unknown"}}
                """);
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        when(rabbit.execute(any(ChannelCallback.class))).thenThrow(new AmqpException("offline"));
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.execute(any(RedisCallback.class)))
                .thenThrow(new DataAccessResourceFailureException("offline"));
        AdminClient admin = mock(AdminClient.class);
        DescribeClusterResult cluster = mock(DescribeClusterResult.class);
        KafkaFuture<Collection<Node>> nodes = mock();
        when(admin.describeCluster()).thenReturn(cluster);
        when(cluster.nodes()).thenReturn(nodes);
        when(nodes.get(3, TimeUnit.SECONDS)).thenThrow(new ExecutionException(new RuntimeException("offline")));
        try (MockedStatic<AdminClient> admins = mockStatic(AdminClient.class)) {
            admins.when(() -> AdminClient.create(anyMap())).thenReturn(admin);
            PortalHealthResponse response = service(
                    transaction.client(), analysis.client(), rabbit, redis).check();

            assertEquals("DOWN", response.status());
            assertEquals("UNKNOWN", response.components().stream()
                    .filter(component -> component.name().equals("Serviço de Análise · database"))
                    .findFirst().orElseThrow().status());
            assertEquals("UNKNOWN", response.components().stream()
                    .filter(component -> component.name().equals("Serviço de Análise · malformed"))
                    .findFirst().orElseThrow().status());
            transaction.server().verify();
            analysis.server().verify();
        }
    }

    @Test
    void marksKafkaDownWhenTheHealthCheckIsInterrupted() throws Exception {
        TestClient transaction = client("transaction", "{\"status\":\"UP\"}");
        TestClient analysis = client("analysis", "{\"status\":\"UP\"}");
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        Channel channel = mock(Channel.class);
        when(channel.isOpen()).thenReturn(true);
        when(rabbit.execute(any(ChannelCallback.class))).thenAnswer(invocation -> {
            ChannelCallback<?> callback = invocation.getArgument(0);
            return callback.doInRabbit(channel);
        });
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        RedisConnection connection = mock(RedisConnection.class);
        when(connection.ping()).thenReturn("PONG");
        when(redis.execute(any(RedisCallback.class))).thenAnswer(invocation -> {
            RedisCallback<String> callback = invocation.getArgument(0);
            return callback.doInRedis(connection);
        });
        AdminClient admin = mock(AdminClient.class);
        DescribeClusterResult cluster = mock(DescribeClusterResult.class);
        KafkaFuture<Collection<Node>> nodes = mock();
        when(admin.describeCluster()).thenReturn(cluster);
        when(cluster.nodes()).thenReturn(nodes);
        when(nodes.get(3, TimeUnit.SECONDS)).thenThrow(new InterruptedException());
        try (MockedStatic<AdminClient> admins = mockStatic(AdminClient.class)) {
            admins.when(() -> AdminClient.create(anyMap())).thenReturn(admin);
            PortalHealthResponse response = service(
                    transaction.client(), analysis.client(), rabbit, redis).check();

            assertEquals("DOWN", response.status());
            assertTrue(Thread.currentThread().isInterrupted());
            assertEquals("Verificação interrompida", response.components().stream()
                    .filter(component -> component.name().equals("Kafka"))
                    .findFirst().orElseThrow().description());
        } finally {
            Thread.interrupted();
        }
    }

    private PortalHealthService service(
            RestClient transaction,
            RestClient analysis,
            RabbitTemplate rabbit,
            StringRedisTemplate redis) {
        return new PortalHealthService(transaction, analysis, rabbit, redis, "localhost:9092");
    }

    private TestClient client(String name, String body) {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://" + name);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://" + name + "/actuator/health"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
        return new TestClient(builder.build(), server);
    }

    private TestClient clientWithServerError(String name) {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://" + name);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://" + name + "/actuator/health")).andRespond(withServerError());
        return new TestClient(builder.build(), server);
    }

    private record TestClient(RestClient client, MockRestServiceServer server) {
    }
}
