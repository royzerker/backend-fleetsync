package com.fleetsync.websocket;

import java.nio.charset.StandardCharsets;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import com.fleetsync.websocket.RealtimePublisher.Envelope;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * Recibe los sobres del canal {@code fleetsync:events:realtime} y los entrega a
 * las sesiones STOMP de esta instancia (CLAUDE.md §8.1). Un usuario sin sesión en
 * esta instancia simplemente no recibe nada aquí.
 */
@Slf4j
@Configuration
public class RealtimeRedisListener implements MessageListener {

    private final RealtimePublisher publisher;
    private final JsonMapper jsonMapper;

    public RealtimeRedisListener(RealtimePublisher publisher, JsonMapper jsonMapper) {
        this.publisher = publisher;
        this.jsonMapper = jsonMapper;
    }

    @Bean
    RedisMessageListenerContainer realtimeListenerContainer(RedisConnectionFactory connectionFactory) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(this, new ChannelTopic(RealtimePublisher.CHANNEL));
        return container;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            Envelope envelope = jsonMapper.readValue(new String(message.getBody(), StandardCharsets.UTF_8), Envelope.class);
            publisher.deliverLocally(envelope);
        } catch (RuntimeException ex) {
            log.warn("Mensaje en tiempo real descartado: no se pudo procesar", ex);
        }
    }
}
