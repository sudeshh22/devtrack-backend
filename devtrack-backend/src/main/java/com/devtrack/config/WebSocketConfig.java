package com.devtrack.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * WebSocket + STOMP configuration for real-time Kanban board updates.
 *
 * How it works:
 *  - Client connects via SockJS to /ws
 *  - Client subscribes to topics e.g. /topic/project/1/tasks
 *  - When a task is created/moved, server broadcasts to that topic
 *  - All board members see updates in real time — no polling needed
 *
 * Frontend usage (React):
 *   const client = new Client({ brokerURL: 'ws://localhost:8080/ws' });
 *   client.subscribe('/topic/project/1/tasks', (msg) => { ... });
 *   client.publish({ destination: '/app/task/move', body: JSON.stringify(payload) });
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        // In-memory broker for topics (use RabbitMQ/ActiveMQ in production)
        registry.enableSimpleBroker(
            "/topic",   // broadcast: /topic/project/{id}/tasks
            "/queue"    // point-to-point: /queue/notifications/{userId}
        );

        // Client sends messages to /app/... — handled by @MessageMapping methods
        registry.setApplicationDestinationPrefixes("/app");

        // User-specific destinations: /user/{username}/queue/...
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry
            .addEndpoint("/ws")
            .setAllowedOriginPatterns("*")   // tighten in production
            .withSockJS();                   // SockJS fallback for browsers without native WS
    }
}
