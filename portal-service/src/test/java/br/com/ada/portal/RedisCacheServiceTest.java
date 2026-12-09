package br.com.ada.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisServerCommands;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;

class RedisCacheServiceTest {
    @Test
    void reportsPingCachedAnalysisCountAndMemory() {
        StringRedisTemplate template = mock();
        RedisConnection connection = mock();
        Cursor<byte[]> cursor = mock();
        RedisServerCommands serverCommands = mock();
        Properties memory = new Properties();
        memory.setProperty("used_memory_human", "1.25M");
        when(connection.ping()).thenReturn("PONG");
        when(connection.scan(any(ScanOptions.class))).thenReturn(cursor);
        when(cursor.hasNext()).thenReturn(true, true, false);
        when(connection.serverCommands()).thenReturn(serverCommands);
        when(serverCommands.info("memory")).thenReturn(memory);
        when(template.execute(any(RedisCallback.class))).thenAnswer(invocation -> {
            RedisCallback<RedisCacheStatus> callback = invocation.getArgument(0);
            return callback.doInRedis(connection);
        });

        RedisCacheStatus status = new RedisCacheService(template).inspect();

        assertEquals("UP", status.status());
        assertEquals(2, status.cachedAnalyses());
        assertEquals("1.25M", status.memoryUsed());
    }

    @Test
    void reportsDownAndUnavailableMemoryWhenRedisReturnsNoPongOrInfo() {
        StringRedisTemplate template = mock();
        RedisConnection connection = mock();
        Cursor<byte[]> cursor = mock();
        RedisServerCommands serverCommands = mock();
        when(connection.ping()).thenReturn("NOPE");
        when(connection.scan(any(ScanOptions.class))).thenReturn(cursor);
        when(cursor.hasNext()).thenReturn(false);
        when(connection.serverCommands()).thenReturn(serverCommands);
        when(serverCommands.info("memory")).thenReturn(null);
        when(template.execute(any(RedisCallback.class))).thenAnswer(invocation -> {
            RedisCallback<RedisCacheStatus> callback = invocation.getArgument(0);
            return callback.doInRedis(connection);
        });

        RedisCacheStatus status = new RedisCacheService(template).inspect();

        assertEquals("DOWN", status.status());
        assertEquals(0, status.cachedAnalyses());
        assertEquals("Indisponível", status.memoryUsed());
    }
}
