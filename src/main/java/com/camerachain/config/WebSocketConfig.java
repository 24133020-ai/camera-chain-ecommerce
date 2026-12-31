package com.camerachain.config;

import com.camerachain.security.AppUserDetails;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.socket.config.annotation.*;

import java.util.Set;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
    private static final Set<String> USER_QUEUES = Set.of("/user/queue/chat", "/user/queue/notify", "/user/queue/chat-errors");

    @Override
    public void registerStompEndpoints(StompEndpointRegistry endpoints) {
        endpoints.addEndpoint("/ws").withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/queue");
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
        registry.setPreservePublishOrder(true);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registry) {
        registry.setMessageSizeLimit(12 * 1024).setSendBufferSizeLimit(128 * 1024);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor headers = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (headers == null || headers.getCommand() == null) return message;
                if (headers.getCommand() == org.springframework.messaging.simp.stomp.StompCommand.DISCONNECT) return message;
                if (!(headers.getUser() instanceof Authentication authentication) || !authentication.isAuthenticated()
                        || !(authentication.getPrincipal() instanceof AppUserDetails)) {
                    throw new AccessDeniedException("Phiên WebSocket cần đăng nhập");
                }
                boolean allowed = switch (headers.getCommand()) {
                    case CONNECT, STOMP, UNSUBSCRIBE -> true;
                    case SEND -> "/app/chat".equals(headers.getDestination());
                    case SUBSCRIBE -> headers.getDestination() != null && USER_QUEUES.contains(headers.getDestination());
                    default -> false;
                };
                if (!allowed) throw new AccessDeniedException("Kênh WebSocket không hợp lệ");
                return message;
            }
        });
    }
}
