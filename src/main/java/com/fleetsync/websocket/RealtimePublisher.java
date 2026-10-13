package com.fleetsync.websocket;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;

import com.fleetsync.config.RedisConfig;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Component
@RequiredArgsConstructor
public class RealtimePublisher {
    public static final String CHANNEL = RedisConfig.KEY_PREFIX + "events:realtime";
    private static final Map<String, Object> JSON_HEADERS =
            Map.of(MessageHeaders.CONTENT_TYPE, MimeTypeUtils.APPLICATION_JSON);

    private final StringRedisTemplate redisTemplate;
    private final SimpMessagingTemplate messagingTemplate;
    private final JsonMapper jsonMapper;

    public record Envelope(String destination, UUID userId, JsonNode payload) {
    }

    public void toTopic(String destination, Object payload) {
        publish(new Envelope(destination, null, jsonMapper.valueToTree(payload)));
    }

    public void toUser(UUID userId, String destination, Object payload) {
        publish(new Envelope(destination, userId, jsonMapper.valueToTree(payload)));
    }

    private void publish(Envelope envelope) {
        try {
            redisTemplate.convertAndSend(CHANNEL, jsonMapper.writeValueAsString(envelope));
        } catch (RuntimeException ex) {
            log.warn("Redis Pub/Sub no disponible; se entrega solo en esta instancia", ex);
            deliverLocally(envelope);
        }
    }

    void deliverLocally(Envelope envelope) {
        byte[] body = jsonMapper.writeValueAsString(envelope.payload()).getBytes(StandardCharsets.UTF_8);
        if (envelope.userId() != null) {
            messagingTemplate.convertAndSendToUser(envelope.userId().toString(), envelope.destination(), body, JSON_HEADERS);
        } else {
            messagingTemplate.convertAndSend(envelope.destination(), body, JSON_HEADERS);
        }
    }
}
