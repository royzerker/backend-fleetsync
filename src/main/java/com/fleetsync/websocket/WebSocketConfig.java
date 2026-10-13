package com.fleetsync.websocket;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import com.fleetsync.config.FleetsyncProperties;

/**
 * STOMP sobre WebSocket nativo (CLAUDE.md §8.1): endpoint {@code /ws}, prefijo de
 * aplicación {@code /app}, broker simple en memoria para {@code /topic} y
 * {@code /queue}, destinos de usuario en {@code /user}. Varias instancias se
 * sincronizan por Redis Pub/Sub ({@link RealtimePublisher}).
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    /** Heartbeats servidor ↔ cliente cada 10 s para detectar conexiones caídas. */
    private static final long[] HEARTBEAT_MS = { 10_000, 10_000 };

    private final FleetsyncProperties properties;
    private final StompAuthChannelInterceptor authInterceptor;
    private TaskScheduler heartbeatScheduler;

    public WebSocketConfig(FleetsyncProperties properties, StompAuthChannelInterceptor authInterceptor) {
        this.properties = properties;
        this.authInterceptor = authInterceptor;
    }

    /** El scheduler del broker se crea después de esta configuración, por eso se inyecta de forma diferida. */
    @Autowired
    public void setHeartbeatScheduler(@Lazy TaskScheduler messageBrokerTaskScheduler) {
        this.heartbeatScheduler = messageBrokerTaskScheduler;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws")
                .setAllowedOriginPatterns(properties.cors().allowedOrigins().toArray(String[]::new));
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
        registry.enableSimpleBroker("/topic", "/queue")
                .setHeartbeatValue(HEARTBEAT_MS)
                .setTaskScheduler(heartbeatScheduler);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(authInterceptor);
    }
}
